package com.infracare.worker;

import com.infracare.contracts.RecoveryActionDefinition;
import com.infracare.contracts.RecoveryOperationType;
import com.infracare.contracts.WorkerTaskStatus;
import com.infracare.contracts.WorkerTaskType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Component
public class WorkerTaskProcessor implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(WorkerTaskProcessor.class);
    private static final int MAX_LOG_BYTES = 16 * 1024;
    private static final int MAX_LOG_LINES = 100;
    private static final List<Pattern> REDACT_PATTERNS =
            List.of(
                    Pattern.compile(
                            "(?i)(Authorization\\s*[:=]\\s*(?:Bearer|Basic)\\s+)[^\\s,;\"']+"),
                    Pattern.compile("([a-zA-Z][a-zA-Z0-9+.-]*://[^\\s:/@]+:)[^\\s/@]+(@)"),
                    Pattern.compile(
                            "(?i)((?:password|passwd|pwd|secret|token|api[_-]?key|access[_-]?key|client[_-]?secret)\\s*[:=]\\s*[\"']?)[^\\s,;\"'&]+"));

    private final JdbcTemplate jdbcTemplate;
    private final DockerGateway dockerGateway;
    private final WorkerCatalogueService catalogueService;
    private final WorkerAuditLogger auditLogger;
    private final WorkerProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public WorkerTaskProcessor(
            JdbcTemplate jdbcTemplate,
            DockerGateway dockerGateway,
            WorkerCatalogueService catalogueService,
            WorkerAuditLogger auditLogger,
            WorkerProperties properties,
            ObjectMapper objectMapper,
            Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.dockerGateway = dockerGateway;
        this.catalogueService = catalogueService;
        this.auditLogger = auditLogger;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Recover any task abandoned in RUNNING state on startup -> mark TIMED_OUT, never re-run
        Instant now = clock.instant();
        List<UUID> staleIds =
                jdbcTemplate.query(
                        "SELECT id FROM worker_task WHERE status = 'RUNNING'",
                        (rs, rn) -> rs.getObject("id", UUID.class));
        for (UUID id : staleIds) {
            int updated =
                    jdbcTemplate.update(
                            "UPDATE worker_task SET status = 'TIMED_OUT', finished_at = ?, execution_result = CAST(? AS jsonb), version = version + 1 WHERE id = ? AND status = 'RUNNING'",
                            Timestamp.from(now),
                            toJson(Map.of("error", "Worker restarted while task was running")),
                            id);
            if (updated > 0) {
                auditLogger.record(
                        "TASK_TIMED_OUT_ON_STARTUP",
                        "WORKER_TASK",
                        id.toString(),
                        null,
                        null,
                        Map.of("reason", "orphaned_running_task"));
            }
        }
    }

    @Scheduled(fixedDelayString = "${infracare.worker.poll-interval-ms:3000}")
    public void pollAndExecute() {
        Optional<ClaimedTask> claimed = claimNextApprovedTask();
        while (claimed.isPresent()) {
            executeClaimedTask(claimed.get());
            claimed = claimNextApprovedTask();
        }
    }

    @Transactional
    public Optional<ClaimedTask> claimNextApprovedTask() {
        String instanceId =
                properties.worker() != null && properties.worker().instanceId() != null
                        ? properties.worker().instanceId()
                        : "worker-1";
        Instant now = clock.instant();
        List<ClaimedTask> rows =
                jdbcTemplate.query(
                        """
                        UPDATE worker_task
                        SET status = 'RUNNING',
                            claimed_at = ?,
                            claimed_by = ?,
                            started_at = ?,
                            version = version + 1
                        WHERE id = (
                            SELECT id FROM worker_task
                            WHERE status = 'APPROVED'
                              AND (approval_expires_at IS NULL OR approval_expires_at > ?)
                            ORDER BY requested_at ASC
                            FOR UPDATE SKIP LOCKED
                            LIMIT 1
                        )
                        RETURNING id, reference, task_type, incident_id, service_id, action_id,
                                  requested_by, approved_by, approval_expires_at, correlation_id
                        """,
                        this::mapClaimedTask,
                        Timestamp.from(now),
                        instanceId,
                        Timestamp.from(now),
                        Timestamp.from(now));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public void executeClaimedTask(ClaimedTask task) {
        try {
            WorkerTaskType taskType;
            try {
                taskType = WorkerTaskType.valueOf(task.taskType());
            } catch (IllegalArgumentException ex) {
                markFinished(
                        task,
                        WorkerTaskStatus.EXECUTION_FAILED,
                        Map.of("error", "REJECTED_UNKNOWN_TASK_TYPE"));
                return;
            }

            ServiceInfo svc = loadServiceInfo(task.serviceId()).orElse(null);
            if (svc == null) {
                markFinished(
                        task,
                        WorkerTaskStatus.EXECUTION_FAILED,
                        Map.of("error", "SERVICE_NOT_FOUND"));
                return;
            }

            switch (taskType) {
                case DIAGNOSTIC_SNAPSHOT -> handleDiagnosticSnapshot(task, svc);
                case RECOVERY_ACTION -> handleRecoveryAction(task, svc);
                case LAB_ACTION -> handleLabAction(task, svc);
            }
        } catch (Exception ex) {
            log.error("Task {} failed unexpectedly: {}", task.reference(), ex.getMessage());
            markFinished(
                    task,
                    WorkerTaskStatus.EXECUTION_FAILED,
                    Map.of("error", ex.getMessage() == null ? "execution_error" : ex.getMessage()));
        }
    }

    private void handleDiagnosticSnapshot(ClaimedTask task, ServiceInfo svc) {
        String containerName = resolveSnapshotContainer(svc);
        if (containerName == null) {
            markFinished(
                    task,
                    WorkerTaskStatus.EXECUTED,
                    Map.of("status", "no_container_mapped", "log_tail", ""));
            return;
        }
        DockerGateway.ContainerSnapshot snap = dockerGateway.inspect(containerName);
        if (!snap.exists() || !snap.hasLabLabel()) {
            markFinished(
                    task,
                    WorkerTaskStatus.EXECUTED,
                    Map.of(
                            "status",
                            snap.exists() ? "missing_lab_label" : "not_found",
                            "exit_code",
                            -1,
                            "oom_killed",
                            false,
                            "log_tail",
                            ""));
            return;
        }
        String logs =
                redact(dockerGateway.fetchLogsTail(containerName, MAX_LOG_LINES, MAX_LOG_BYTES));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("container", containerName);
        result.put("status", snap.status());
        result.put("exit_code", snap.exitCode());
        result.put("oom_killed", snap.oomKilled());
        result.put("restart_count", snap.restartCount());
        result.put("log_tail", logs);
        markFinished(task, WorkerTaskStatus.EXECUTED, result);
    }

    private void handleRecoveryAction(ClaimedTask task, ServiceInfo svc) {
        boolean requireSeparate =
                properties.recovery() == null || properties.recovery().requireSeparateApprover();
        if (task.approvedBy() == null
                || (requireSeparate && task.approvedBy().equals(task.requestedBy()))) {
            markFinished(
                    task,
                    WorkerTaskStatus.EXECUTION_FAILED,
                    Map.of("error", "FOUR_EYES_RULE_VIOLATION"));
            return;
        }
        if (task.approvalExpiresAt() != null && clock.instant().isAfter(task.approvalExpiresAt())) {
            markFinished(task, WorkerTaskStatus.EXPIRED, Map.of("error", "APPROVAL_EXPIRED"));
            return;
        }

        RecoveryActionDefinition action =
                catalogueService.catalogue().findAction(task.actionId()).orElse(null);
        if (action == null) {
            markFinished(
                    task, WorkerTaskStatus.EXECUTION_FAILED, Map.of("error", "NOT_ALLOWLISTED"));
            return;
        }
        String containerName = action.containerForService(svc.serviceKey()).orElse(null);
        if (containerName == null) {
            markFinished(
                    task, WorkerTaskStatus.EXECUTION_FAILED, Map.of("error", "NOT_ALLOWLISTED"));
            return;
        }

        DockerGateway.ContainerSnapshot snap = dockerGateway.inspect(containerName);
        if (!snap.exists()) {
            markFinished(
                    task,
                    WorkerTaskStatus.EXECUTION_FAILED,
                    Map.of("error", "CONTAINER_NOT_FOUND", "container", containerName));
            return;
        }
        if (!snap.hasLabLabel()) {
            markFinished(
                    task,
                    WorkerTaskStatus.EXECUTION_FAILED,
                    Map.of("error", "MISSING_INFRACARE_LAB_LABEL", "container", containerName));
            return;
        }

        executeContainerOpWithTimeout(task, containerName, action.type(), action.timeoutSeconds());
    }

    private void handleLabAction(ClaimedTask task, ServiceInfo svc) {
        if (!properties.labMode()) {
            markFinished(
                    task, WorkerTaskStatus.EXECUTION_FAILED, Map.of("error", "LAB_MODE_DISABLED"));
            return;
        }
        RecoveryOperationType opType;
        if ("lab-stop".equals(task.actionId())) {
            opType = RecoveryOperationType.CONTAINER_STOP;
        } else if ("lab-start".equals(task.actionId())) {
            opType = RecoveryOperationType.CONTAINER_START;
        } else {
            markFinished(
                    task, WorkerTaskStatus.EXECUTION_FAILED, Map.of("error", "NOT_ALLOWLISTED"));
            return;
        }
        String containerName = resolveSnapshotContainer(svc);
        if (containerName == null) {
            markFinished(
                    task,
                    WorkerTaskStatus.EXECUTION_FAILED,
                    Map.of("error", "NO_CONTAINER_TARGET"));
            return;
        }
        DockerGateway.ContainerSnapshot snap = dockerGateway.inspect(containerName);
        if (!snap.exists() || !snap.hasLabLabel()) {
            markFinished(
                    task,
                    WorkerTaskStatus.EXECUTION_FAILED,
                    Map.of("error", "MISSING_OR_UNLABELLED_LAB_CONTAINER"));
            return;
        }
        executeContainerOpWithTimeout(task, containerName, opType, 30);
    }

    private void executeContainerOpWithTimeout(
            ClaimedTask task,
            String containerName,
            RecoveryOperationType opType,
            int timeoutSeconds) {
        CompletableFuture<Void> future =
                CompletableFuture.runAsync(
                        () -> {
                            switch (opType) {
                                case CONTAINER_RESTART ->
                                        dockerGateway.restartContainer(
                                                containerName, timeoutSeconds);
                                case CONTAINER_STOP ->
                                        dockerGateway.stopContainer(containerName, timeoutSeconds);
                                case CONTAINER_START -> dockerGateway.startContainer(containerName);
                            }
                        });
        try {
            future.get(timeoutSeconds, TimeUnit.SECONDS);
            DockerGateway.ContainerSnapshot after = dockerGateway.inspect(containerName);
            markFinished(
                    task,
                    WorkerTaskStatus.EXECUTED,
                    Map.of(
                            "container",
                            containerName,
                            "operation",
                            opType.name(),
                            "postStatus",
                            after.status()));
        } catch (TimeoutException tex) {
            future.cancel(true);
            markFinished(
                    task,
                    WorkerTaskStatus.TIMED_OUT,
                    Map.of(
                            "container",
                            containerName,
                            "error",
                            "Timed out after " + timeoutSeconds + "s"));
        } catch (Exception ex) {
            markFinished(
                    task,
                    WorkerTaskStatus.EXECUTION_FAILED,
                    Map.of(
                            "container",
                            containerName,
                            "error",
                            ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage()));
        }
    }

    private void markFinished(
            ClaimedTask task, WorkerTaskStatus status, Map<String, Object> result) {
        Instant finished = clock.instant();
        jdbcTemplate.update(
                "UPDATE worker_task SET status = ?, finished_at = ?, execution_result = CAST(? AS jsonb), version = version + 1 WHERE id = ?",
                status.name(),
                Timestamp.from(finished),
                toJson(result),
                task.id());
        auditLogger.record(
                "WORKER_TASK_" + status.name(),
                "WORKER_TASK",
                task.id().toString(),
                task.incidentId(),
                task.correlationId(),
                Map.of(
                        "reference",
                        task.reference(),
                        "taskType",
                        task.taskType(),
                        "actionId",
                        task.actionId(),
                        "status",
                        status.name()));
    }

    private Optional<ServiceInfo> loadServiceInfo(UUID serviceId) {
        List<ServiceInfo> rows =
                jdbcTemplate.query(
                        "SELECT id, service_key, container_ref FROM service WHERE id = ?",
                        (rs, rn) ->
                                new ServiceInfo(
                                        rs.getObject("id", UUID.class),
                                        rs.getString("service_key"),
                                        rs.getString("container_ref")),
                        serviceId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    private String resolveSnapshotContainer(ServiceInfo svc) {
        for (RecoveryActionDefinition action : catalogueService.catalogue().allActions()) {
            Optional<String> mapped = action.containerForService(svc.serviceKey());
            if (mapped.isPresent()) {
                return mapped.get();
            }
        }
        if (svc.containerRef() != null && !svc.containerRef().isBlank()) {
            return svc.containerRef().startsWith("infracare-")
                    ? svc.containerRef()
                    : "infracare-" + svc.containerRef();
        }
        return null;
    }

    private ClaimedTask mapClaimedTask(ResultSet rs, int rowNum) throws SQLException {
        Timestamp expTs = rs.getTimestamp("approval_expires_at");
        return new ClaimedTask(
                rs.getObject("id", UUID.class),
                rs.getString("reference"),
                rs.getString("task_type"),
                rs.getObject("incident_id", UUID.class),
                rs.getObject("service_id", UUID.class),
                rs.getString("action_id"),
                rs.getObject("requested_by", UUID.class),
                rs.getObject("approved_by", UUID.class),
                expTs == null ? null : expTs.toInstant(),
                rs.getString("correlation_id"));
    }

    private String redact(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String out = REDACT_PATTERNS.get(0).matcher(raw).replaceAll("$1[REDACTED]");
        out = REDACT_PATTERNS.get(1).matcher(out).replaceAll("$1[REDACTED]$2");
        out = REDACT_PATTERNS.get(2).matcher(out).replaceAll("$1[REDACTED]");
        return out;
    }

    private String toJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception ex) {
            return "{}";
        }
    }

    public record ClaimedTask(
            UUID id,
            String reference,
            String taskType,
            UUID incidentId,
            UUID serviceId,
            String actionId,
            UUID requestedBy,
            UUID approvedBy,
            Instant approvalExpiresAt,
            String correlationId) {}

    public record ServiceInfo(UUID id, String serviceKey, String containerRef) {}
}
