package com.infracare.api.recovery.domain;

import com.infracare.api.alerting.domain.PrometheusClient;
import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.domain.CorrelationContext;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.common.domain.IncidentDomainEvent;
import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.api.diagnostic.domain.DiagnosticSnapshotPort;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.domain.PlatformMetricsService;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.domain.ProbeService;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.recovery.persistence.WorkerTaskEntity;
import com.infracare.api.recovery.persistence.WorkerTaskRepository;
import com.infracare.contracts.ActorType;
import com.infracare.contracts.HealthCheckType;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.RecoveryActionDefinition;
import com.infracare.contracts.ResolutionType;
import com.infracare.contracts.WorkerTaskStatus;
import com.infracare.contracts.WorkerTaskType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecoveryService implements DiagnosticSnapshotPort {

    private final WorkerTaskRepository taskRepository;
    private final ActionCatalogueService catalogueService;
    private final IncidentService incidentService;
    private final InventoryService inventoryService;
    private final ProbeService probeService;
    private final PrometheusClient prometheusClient;
    private final AuditService auditService;
    private final PlatformMetricsService metricsService;
    private final InfraCareProperties properties;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public RecoveryService(
            WorkerTaskRepository taskRepository,
            ActionCatalogueService catalogueService,
            IncidentService incidentService,
            InventoryService inventoryService,
            ProbeService probeService,
            PrometheusClient prometheusClient,
            AuditService auditService,
            PlatformMetricsService metricsService,
            InfraCareProperties properties,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.taskRepository = taskRepository;
        this.catalogueService = catalogueService;
        this.incidentService = incidentService;
        this.inventoryService = inventoryService;
        this.probeService = probeService;
        this.prometheusClient = prometheusClient;
        this.auditService = auditService;
        this.metricsService = metricsService;
        this.properties = properties;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Map<String, Object>> latestSnapshotForIncident(UUID incidentId) {
        return taskRepository
                .findTopByIncidentIdAndTaskTypeAndStatusOrderByFinishedAtDesc(
                        incidentId, WorkerTaskType.DIAGNOSTIC_SNAPSHOT, WorkerTaskStatus.EXECUTED)
                .map(WorkerTaskEntity::getExecutionResult);
    }

    @Override
    @Transactional
    public void requestSnapshotIfMissing(UUID incidentId, UUID serviceId, String actorUsername) {
        boolean activeExists =
                taskRepository
                        .findTopByIncidentIdAndTaskTypeAndStatusInOrderByRequestedAtDesc(
                                incidentId,
                                WorkerTaskType.DIAGNOSTIC_SNAPSHOT,
                                List.of(WorkerTaskStatus.APPROVED, WorkerTaskStatus.RUNNING))
                        .isPresent();
        if (activeExists) {
            return;
        }
        Instant now = clock.instant();
        String ref = formatRef(taskRepository.nextReferenceNumber());
        WorkerTaskEntity snap =
                new WorkerTaskEntity(
                        UUID.randomUUID(),
                        ref,
                        WorkerTaskType.DIAGNOSTIC_SNAPSHOT,
                        incidentId,
                        serviceId,
                        "diagnostic-snapshot",
                        WorkerTaskStatus.APPROVED,
                        "Automatic diagnostic snapshot",
                        null,
                        now,
                        MDC.get(CorrelationContext.MDC_KEY));
        snap.setApprovedAt(now);
        snap.setApprovalExpiresAt(now.plusSeconds(300));
        taskRepository.save(snap);
    }

    @Transactional(readOnly = true)
    public List<WorkerTaskEntity> listForIncident(UUID incidentId) {
        incidentService.requireIncident(incidentId);
        return taskRepository.findByIncidentIdOrderByRequestedAtDesc(incidentId);
    }

    @Transactional(readOnly = true)
    public List<WorkerTaskEntity> listPendingApprovals() {
        return taskRepository.findByTaskTypeAndStatusIn(
                WorkerTaskType.RECOVERY_ACTION, List.of(WorkerTaskStatus.REQUESTED));
    }

    @Transactional(readOnly = true)
    public WorkerTaskEntity requireTask(UUID id) {
        return taskRepository
                .findById(id)
                .orElseThrow(
                        () ->
                                new DomainException(
                                        HttpStatus.NOT_FOUND,
                                        "RECOVERY_TASK_NOT_FOUND",
                                        "Recovery task not found: " + id));
    }

    @Transactional
    public WorkerTaskEntity requestRecovery(
            UUID incidentId,
            String actionId,
            String reason,
            UUID requesterId,
            String requesterUsername) {
        IncidentEntity incident = incidentService.requireIncident(incidentId);
        if (incident.getStatus() != IncidentStatus.ACKNOWLEDGED
                && incident.getStatus() != IncidentStatus.INVESTIGATING) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TRANSITION",
                    "Incident must be ACKNOWLEDGED or INVESTIGATING before requesting recovery (current: "
                            + incident.getStatus()
                            + ")");
        }

        ServiceEntity service = inventoryService.requireService(incident.getServiceId());
        RecoveryActionDefinition action =
                catalogueService
                        .findAction(actionId)
                        .orElseThrow(
                                () ->
                                        new DomainException(
                                                HttpStatus.BAD_REQUEST,
                                                "NOT_ALLOWLISTED",
                                                "Recovery action '"
                                                        + actionId
                                                        + "' is not in the catalogue"));
        if (!action.supportsService(service.getServiceKey(), service.getServiceType())) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "NOT_ALLOWLISTED",
                    "Recovery action '"
                            + actionId
                            + "' is not allowlisted for service '"
                            + service.getServiceKey()
                            + "'");
        }

        Instant now = clock.instant();
        String ref = formatRef(taskRepository.nextReferenceNumber());
        WorkerTaskEntity task =
                new WorkerTaskEntity(
                        UUID.randomUUID(),
                        ref,
                        WorkerTaskType.RECOVERY_ACTION,
                        incidentId,
                        service.getId(),
                        action.id(),
                        WorkerTaskStatus.REQUESTED,
                        reason,
                        requesterId,
                        now,
                        MDC.get(CorrelationContext.MDC_KEY));

        WorkerTaskEntity saved;
        try {
            saved = taskRepository.saveAndFlush(task);
        } catch (DataIntegrityViolationException ex) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ACTIVE_TASK_EXISTS",
                    "An active recovery or lab task already exists for service "
                            + service.getServiceKey());
        }

        incidentService.transitionSystem(
                incidentId,
                IncidentStatus.AWAITING_APPROVAL,
                null,
                null,
                ActorType.USER,
                requesterUsername);

        auditService.record(
                ActorType.USER,
                requesterUsername,
                "RECOVERY_REQUESTED",
                "WORKER_TASK",
                saved.getId().toString(),
                incidentId,
                Map.of(
                        "reference",
                        saved.getReference(),
                        "actionId",
                        action.id(),
                        "serviceKey",
                        service.getServiceKey()));
        eventPublisher.publishEvent(
                new IncidentDomainEvent("task.updated", incidentId, saved.getReference()));
        return saved;
    }

    @Transactional
    public WorkerTaskEntity approveRecovery(UUID taskId, UUID approverId, String approverUsername) {
        WorkerTaskEntity task = requireTask(taskId);
        if (task.getTaskType() != WorkerTaskType.RECOVERY_ACTION) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST, "INVALID_TASK_TYPE", "Task is not a recovery action");
        }
        if (task.getStatus() != WorkerTaskStatus.REQUESTED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INVALID_TASK_STATE",
                    "Task cannot be approved from state " + task.getStatus());
        }
        boolean requireSeparate =
                properties.recovery() == null || properties.recovery().requireSeparateApprover();
        if (requireSeparate && approverId.equals(task.getRequestedBy())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "FOUR_EYES_VIOLATION",
                    "Recovery approval requires a different user than the requester");
        }

        Instant now = clock.instant();
        int expiryMinutes =
                properties.recovery() != null ? properties.recovery().approvalExpiryMinutes() : 15;
        task.setStatus(WorkerTaskStatus.APPROVED);
        task.setApprovedBy(approverId);
        task.setApprovedAt(now);
        task.setApprovalExpiresAt(now.plus(Duration.ofMinutes(expiryMinutes)));
        WorkerTaskEntity saved = taskRepository.save(task);

        if (task.getIncidentId() != null) {
            incidentService.transitionSystem(
                    task.getIncidentId(),
                    IncidentStatus.RECOVERING,
                    null,
                    null,
                    ActorType.USER,
                    approverUsername);
        }

        auditService.record(
                ActorType.USER,
                approverUsername,
                "RECOVERY_APPROVED",
                "WORKER_TASK",
                saved.getId().toString(),
                task.getIncidentId(),
                Map.of("reference", saved.getReference(), "actionId", saved.getActionId()));
        eventPublisher.publishEvent(
                new IncidentDomainEvent(
                        "task.updated", task.getIncidentId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public WorkerTaskEntity rejectRecovery(
            UUID taskId, UUID actorId, String actorUsername, String reason) {
        WorkerTaskEntity task = requireTask(taskId);
        if (task.getStatus() != WorkerTaskStatus.REQUESTED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INVALID_TASK_STATE",
                    "Task cannot be rejected from state " + task.getStatus());
        }
        task.setStatus(WorkerTaskStatus.REJECTED);
        task.setApprovedBy(actorId);
        task.setFinishedAt(clock.instant());
        if (reason != null && !reason.isBlank()) {
            task.setReason(reason.trim());
        }
        WorkerTaskEntity saved = taskRepository.save(task);
        if (task.getIncidentId() != null) {
            incidentService.transitionSystem(
                    task.getIncidentId(),
                    IncidentStatus.INVESTIGATING,
                    null,
                    null,
                    ActorType.USER,
                    actorUsername);
        }
        auditService.record(
                ActorType.USER,
                actorUsername,
                "RECOVERY_REJECTED",
                "WORKER_TASK",
                saved.getId().toString(),
                task.getIncidentId(),
                Map.of("reference", saved.getReference(), "reason", String.valueOf(reason)));
        eventPublisher.publishEvent(
                new IncidentDomainEvent(
                        "task.updated", task.getIncidentId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public WorkerTaskEntity cancelRecovery(UUID taskId, String actorUsername) {
        WorkerTaskEntity task = requireTask(taskId);
        if (task.getStatus() != WorkerTaskStatus.REQUESTED
                && task.getStatus() != WorkerTaskStatus.APPROVED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INVALID_TASK_STATE",
                    "Task cannot be cancelled from state " + task.getStatus());
        }
        task.setStatus(WorkerTaskStatus.CANCELLED);
        task.setFinishedAt(clock.instant());
        WorkerTaskEntity saved = taskRepository.save(task);
        if (task.getIncidentId() != null) {
            IncidentEntity inc = incidentService.requireIncident(task.getIncidentId());
            if (inc.getStatus() == IncidentStatus.AWAITING_APPROVAL
                    || inc.getStatus() == IncidentStatus.RECOVERING) {
                incidentService.transitionSystem(
                        task.getIncidentId(),
                        IncidentStatus.INVESTIGATING,
                        null,
                        null,
                        ActorType.USER,
                        actorUsername);
            }
        }
        auditService.record(
                ActorType.USER,
                actorUsername,
                "RECOVERY_CANCELLED",
                "WORKER_TASK",
                saved.getId().toString(),
                task.getIncidentId(),
                Map.of("reference", saved.getReference()));
        eventPublisher.publishEvent(
                new IncidentDomainEvent(
                        "task.updated", task.getIncidentId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public void processPendingVerificationsAndFailures() {
        Instant now = clock.instant();
        // 1. Expire stale APPROVED recovery approvals
        for (WorkerTaskEntity expired :
                taskRepository.findByStatusAndApprovalExpiresAtBefore(
                        WorkerTaskStatus.APPROVED, now)) {
            if (expired.getTaskType() != WorkerTaskType.RECOVERY_ACTION) {
                continue;
            }
            expired.setStatus(WorkerTaskStatus.EXPIRED);
            expired.setFinishedAt(now);
            taskRepository.save(expired);
            returnIncidentToInvestigating(expired, "Recovery approval expired before execution.");
            auditService.record(
                    ActorType.SYSTEM,
                    "system",
                    "RECOVERY_EXPIRED",
                    "WORKER_TASK",
                    expired.getId().toString(),
                    expired.getIncidentId(),
                    Map.of("reference", expired.getReference()));
        }

        // 2. Move failed/timed-out tasks' incidents back to INVESTIGATING
        for (WorkerTaskEntity failed :
                taskRepository.findByTaskTypeAndStatusIn(
                        WorkerTaskType.RECOVERY_ACTION,
                        List.of(WorkerTaskStatus.EXECUTION_FAILED, WorkerTaskStatus.TIMED_OUT))) {
            if (failed.getVerificationResult() == null) {
                failed.setVerificationResult(failed.getStatus().name());
                taskRepository.save(failed);
                returnIncidentToInvestigating(
                        failed, "Recovery execution failed: " + failed.getStatus());
                metricsService.recordRecoveryOutcome(
                        failed.getActionId(),
                        failed.getStatus().name(),
                        durationBetween(failed.getRequestedAt(), failed.getFinishedAt()));
            }
        }

        // 3. Verify EXECUTED recovery actions
        for (WorkerTaskEntity executed :
                taskRepository.findByTaskTypeAndStatusIn(
                        WorkerTaskType.RECOVERY_ACTION, List.of(WorkerTaskStatus.EXECUTED))) {
            verifyExecutedTask(executed);
        }
    }

    public void verifyExecutedTask(WorkerTaskEntity task) {
        task.setStatus(WorkerTaskStatus.VERIFYING);
        task = taskRepository.saveAndFlush(task);

        ServiceEntity service = inventoryService.requireService(task.getServiceId());
        if (service.getHealthCheckType() == HealthCheckType.NONE) {
            task.setStatus(WorkerTaskStatus.VERIFICATION_UNAVAILABLE);
            task.setVerificationResult("VERIFICATION_UNAVAILABLE");
            task.setVerificationDetail(Map.of("reason", "No health check configured on service"));
            taskRepository.save(task);
            returnIncidentToInvestigating(
                    task, "Verification unavailable; manual confirmation required.");
            metricsService.recordRecoveryOutcome(
                    task.getActionId(), "VERIFICATION_UNAVAILABLE", null);
            return;
        }

        int maxAttempts =
                properties.recovery() != null ? properties.recovery().verifyMaxAttempts() : 12;
        int intervalSec =
                properties.recovery() != null ? properties.recovery().verifyIntervalSeconds() : 5;

        ProbeService.ProbeResult lastProbe = null;
        boolean healthy = false;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            lastProbe = probeService.check(service);
            if (lastProbe.success()) {
                healthy = true;
                break;
            }
            if (attempt < maxAttempts && intervalSec > 0) {
                try {
                    Thread.sleep(intervalSec * 1000L);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }

        Double promProbe =
                prometheusClient
                        .querySingleScalar(
                                "probe_success{service=\"" + service.getServiceKey() + "\"}")
                        .orElse(null);

        if (healthy) {
            task.setStatus(WorkerTaskStatus.VERIFIED);
            task.setVerificationResult("VERIFIED");
            task.setVerificationDetail(
                    Map.of(
                            "probeSuccess",
                            true,
                            "latencyMs",
                            lastProbe.latencyMs(),
                            "prometheusProbeSuccess",
                            promProbe == null ? "unavailable" : promProbe));
            taskRepository.save(task);
            if (task.getIncidentId() != null) {
                IncidentEntity inc = incidentService.requireIncident(task.getIncidentId());
                if (inc.getStatus() == IncidentStatus.RECOVERING) {
                    incidentService.transitionSystem(
                            inc.getId(),
                            IncidentStatus.RESOLVED,
                            ResolutionType.RECOVERY_VERIFIED,
                            "Recovery action "
                                    + task.getReference()
                                    + " executed and verified healthy.",
                            ActorType.SYSTEM,
                            "system");
                }
            }
            auditService.record(
                    ActorType.SYSTEM,
                    "system",
                    "RECOVERY_VERIFIED",
                    "WORKER_TASK",
                    task.getId().toString(),
                    task.getIncidentId(),
                    Map.of("reference", task.getReference(), "actionId", task.getActionId()));
            metricsService.recordRecoveryOutcome(
                    task.getActionId(),
                    "VERIFIED",
                    durationBetween(task.getRequestedAt(), clock.instant()));
        } else {
            task.setStatus(WorkerTaskStatus.VERIFICATION_FAILED);
            task.setVerificationResult("VERIFICATION_FAILED");
            task.setVerificationDetail(
                    Map.of(
                            "probeSuccess",
                            false,
                            "error",
                            lastProbe != null && lastProbe.error() != null
                                    ? lastProbe.error()
                                    : "Health check failed",
                            "attempts",
                            maxAttempts));
            taskRepository.save(task);
            returnIncidentToInvestigating(
                    task,
                    "Post-recovery health verification failed after " + maxAttempts + " attempts.");
            auditService.record(
                    ActorType.SYSTEM,
                    "system",
                    "RECOVERY_VERIFICATION_FAILED",
                    "WORKER_TASK",
                    task.getId().toString(),
                    task.getIncidentId(),
                    Map.of("reference", task.getReference(), "actionId", task.getActionId()));
            metricsService.recordRecoveryOutcome(
                    task.getActionId(),
                    "VERIFICATION_FAILED",
                    durationBetween(task.getRequestedAt(), clock.instant()));
        }
        eventPublisher.publishEvent(
                new IncidentDomainEvent("task.updated", task.getIncidentId(), task.getReference()));
    }

    private void returnIncidentToInvestigating(WorkerTaskEntity task, String note) {
        if (task.getIncidentId() == null) {
            return;
        }
        IncidentEntity inc = incidentService.requireIncident(task.getIncidentId());
        if (inc.getStatus() == IncidentStatus.RECOVERING
                || inc.getStatus() == IncidentStatus.AWAITING_APPROVAL) {
            incidentService.transitionSystem(
                    inc.getId(),
                    IncidentStatus.INVESTIGATING,
                    null,
                    note,
                    ActorType.SYSTEM,
                    "system");
        }
    }

    private Duration durationBetween(Instant start, Instant end) {
        if (start == null || end == null) {
            return null;
        }
        return Duration.between(start, end);
    }

    private String formatRef(long seq) {
        return String.format("REC-%04d", seq);
    }
}
