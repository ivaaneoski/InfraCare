package com.infracare.api.lab.domain;

import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.domain.CorrelationContext;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.domain.ProbeService;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.recovery.persistence.WorkerTaskEntity;
import com.infracare.api.recovery.persistence.WorkerTaskRepository;
import com.infracare.contracts.ActorType;
import com.infracare.contracts.WorkerTaskStatus;
import com.infracare.contracts.WorkerTaskType;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

@Service
@ConditionalOnProperty(name = "infracare.lab-mode", havingValue = "true")
public class LabService {

    private static final long COOLDOWN_SECONDS = 15L;

    private final InventoryService inventoryService;
    private final ProbeService probeService;
    private final WorkerTaskRepository taskRepository;
    private final AuditService auditService;
    private final InfraCareProperties properties;
    private final Clock clock;
    private final RestClient restClient;
    private final Map<String, Instant> lastTriggered = new ConcurrentHashMap<>();

    public LabService(
            InventoryService inventoryService,
            ProbeService probeService,
            WorkerTaskRepository taskRepository,
            AuditService auditService,
            InfraCareProperties properties,
            Clock clock) {
        this.inventoryService = inventoryService;
        this.probeService = probeService;
        this.taskRepository = taskRepository;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(2000);
        rf.setReadTimeout(5000);
        this.restClient = RestClient.builder().requestFactory(rf).build();
    }

    public List<ScenarioDefinition> listScenarios() {
        return List.of(
                new ScenarioDefinition(
                        "A",
                        "Web service down",
                        "northwind",
                        "nw-storefront",
                        "Stops container infracare-nw-storefront via worker LAB_ACTION.",
                        "Manual reset or recovery action",
                        probeState("nw-storefront")),
                new ScenarioDefinition(
                        "B",
                        "API service down",
                        "globex",
                        "gx-tracking-api",
                        "Stops container infracare-gx-tracking-api via worker LAB_ACTION.",
                        "Manual reset or recovery action",
                        probeState("gx-tracking-api")),
                new ScenarioDefinition(
                        "C",
                        "High CPU (bounded)",
                        "northwind",
                        "nw-orders-api",
                        "Triggers bounded 90s CPU burn on nw-orders-api (/lab/cpu-burn).",
                        "90 s",
                        probeState("nw-orders-api")),
                new ScenarioDefinition(
                        "D",
                        "Customer database down (dependency correlation)",
                        "northwind",
                        "nw-orders-db",
                        "Stops infracare-nw-orders-db; causes upstream DB + downstream Orders API correlation.",
                        "Manual reset or recovery action",
                        probeState("nw-orders-db")),
                new ScenarioDefinition(
                        "E",
                        "TCP endpoint failure",
                        "northwind",
                        "nw-orders-db",
                        "Stops infracare-nw-orders-db TCP 5432 endpoint.",
                        "Manual reset or recovery action",
                        probeState("nw-orders-db")),
                new ScenarioDefinition(
                        "F",
                        "Degraded latency (bounded)",
                        "northwind",
                        "nw-orders-api",
                        "Injects 1500 ms response delay for 90s on nw-orders-api (/lab/latency).",
                        "90 s",
                        probeState("nw-orders-api")),
                new ScenarioDefinition(
                        "G",
                        "Simulated API error rate (bounded)",
                        "globex",
                        "gx-tracking-api",
                        "Injects 100% HTTP 503 error rate for 90s on gx-tracking-api (/lab/error-rate).",
                        "90 s",
                        probeState("gx-tracking-api")));
    }

    @Transactional
    public Map<String, Object> inject(String scenarioId, String actorUsername) {
        String id = scenarioId.trim().toUpperCase();
        enforceCooldown(id);
        Instant now = clock.instant();
        Map<String, Object> result =
                switch (id) {
                    case "A" ->
                            enqueueLabContainerAction("nw-storefront", "lab-stop", actorUsername);
                    case "B" ->
                            enqueueLabContainerAction("gx-tracking-api", "lab-stop", actorUsername);
                    case "C" ->
                            callDemoLabEndpoint(
                                    "http://nw-orders-api:8080/lab/cpu-burn",
                                    Map.of("durationSeconds", 90, "threads", 2));
                    case "D", "E" ->
                            enqueueLabContainerAction("nw-orders-db", "lab-stop", actorUsername);
                    case "F" ->
                            callDemoLabEndpoint(
                                    "http://nw-orders-api:8080/lab/latency",
                                    Map.of("delayMs", 1500, "durationSeconds", 90));
                    case "G" ->
                            callDemoLabEndpoint(
                                    "http://gx-tracking-api:8080/lab/error-rate",
                                    Map.of("percent", 100, "durationSeconds", 90));
                    default ->
                            throw new DomainException(
                                    HttpStatus.BAD_REQUEST,
                                    "UNKNOWN_SCENARIO",
                                    "Unknown lab scenario: " + scenarioId);
                };
        lastTriggered.put(id, now);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "LAB_SCENARIO_INJECTED",
                "LAB_SCENARIO",
                id,
                null,
                Map.of("scenario", id));
        return result;
    }

    @Transactional
    public Map<String, Object> reset(String scenarioId, String actorUsername) {
        String id = scenarioId.trim().toUpperCase();
        Map<String, Object> result =
                switch (id) {
                    case "A" ->
                            enqueueLabContainerAction("nw-storefront", "lab-start", actorUsername);
                    case "B" ->
                            enqueueLabContainerAction(
                                    "gx-tracking-api", "lab-start", actorUsername);
                    case "C", "F" ->
                            callDemoLabEndpoint("http://nw-orders-api:8080/lab/reset", Map.of());
                    case "D", "E" ->
                            enqueueLabContainerAction("nw-orders-db", "lab-start", actorUsername);
                    case "G" ->
                            callDemoLabEndpoint("http://gx-tracking-api:8080/lab/reset", Map.of());
                    default ->
                            throw new DomainException(
                                    HttpStatus.BAD_REQUEST,
                                    "UNKNOWN_SCENARIO",
                                    "Unknown lab scenario: " + scenarioId);
                };
        auditService.record(
                ActorType.USER,
                actorUsername,
                "LAB_SCENARIO_RESET",
                "LAB_SCENARIO",
                id,
                null,
                Map.of("scenario", id));
        return result;
    }

    private Map<String, Object> enqueueLabContainerAction(
            String serviceKey, String actionId, String actorUsername) {
        ServiceEntity svc =
                inventoryService
                        .findServiceByKey(serviceKey)
                        .orElseThrow(
                                () ->
                                        new DomainException(
                                                HttpStatus.NOT_FOUND,
                                                "SERVICE_NOT_FOUND",
                                                "Lab service not found: " + serviceKey));
        Instant now = clock.instant();
        String ref = String.format("REC-%04d", taskRepository.nextReferenceNumber());
        WorkerTaskEntity task =
                new WorkerTaskEntity(
                        UUID.randomUUID(),
                        ref,
                        WorkerTaskType.LAB_ACTION,
                        null,
                        svc.getId(),
                        actionId,
                        WorkerTaskStatus.APPROVED,
                        "Lab scenario action by " + actorUsername,
                        null,
                        now,
                        MDC.get(CorrelationContext.MDC_KEY));
        task.setApprovedAt(now);
        task.setApprovalExpiresAt(now.plusSeconds(180));
        try {
            WorkerTaskEntity saved = taskRepository.saveAndFlush(task);
            return Map.of(
                    "status",
                    "QUEUED",
                    "taskReference",
                    saved.getReference(),
                    "service",
                    serviceKey,
                    "action",
                    actionId);
        } catch (DataIntegrityViolationException ex) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ACTIVE_TASK_EXISTS",
                    "Another recovery or lab task is active for " + serviceKey);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> callDemoLabEndpoint(String url, Map<String, Object> body) {
        try {
            Map<String, Object> resp =
                    restClient
                            .post()
                            .uri(url)
                            .header(
                                    "X-Lab-Token",
                                    properties.labToken() == null ? "" : properties.labToken())
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(body)
                            .retrieve()
                            .body(Map.class);
            return resp == null ? Map.of("status", "OK") : resp;
        } catch (Exception ex) {
            throw new DomainException(
                    HttpStatus.BAD_GATEWAY,
                    "LAB_ENDPOINT_ERROR",
                    "Failed to call demo lab endpoint: " + ex.getMessage());
        }
    }

    private String probeState(String serviceKey) {
        return inventoryService
                .findServiceByKey(serviceKey)
                .map(s -> probeService.check(s).success() ? "HEALTHY" : "UNAVAILABLE")
                .orElse("UNKNOWN");
    }

    private void enforceCooldown(String scenarioId) {
        Instant last = lastTriggered.get(scenarioId);
        if (last != null && clock.instant().isBefore(last.plusSeconds(COOLDOWN_SECONDS))) {
            throw new DomainException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "LAB_COOLDOWN",
                    "Scenario " + scenarioId + " is in 15s cooldown.");
        }
    }

    public record ScenarioDefinition(
            String id,
            String name,
            String customerKey,
            String serviceKey,
            String description,
            String autoExpiresIn,
            String state) {}
}
