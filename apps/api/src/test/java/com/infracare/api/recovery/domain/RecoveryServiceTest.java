package com.infracare.api.recovery.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.infracare.api.alerting.domain.PrometheusClient;
import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.domain.PlatformMetricsService;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.domain.ProbeService;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.recovery.persistence.WorkerTaskEntity;
import com.infracare.api.recovery.persistence.WorkerTaskRepository;
import com.infracare.contracts.Criticality;
import com.infracare.contracts.HealthCheckType;
import com.infracare.contracts.IncidentSource;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.Priority;
import com.infracare.contracts.ServiceType;
import com.infracare.contracts.Severity;
import com.infracare.contracts.WorkerTaskStatus;
import com.infracare.contracts.WorkerTaskType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class RecoveryServiceTest {

    private WorkerTaskRepository taskRepository;
    private IncidentService incidentService;
    private InventoryService inventoryService;
    private ProbeService probeService;
    private RecoveryService recoveryService;

    private UUID incidentId;
    private UUID serviceId;

    @BeforeEach
    void setUp() {
        taskRepository = mock(WorkerTaskRepository.class);
        incidentService = mock(IncidentService.class);
        inventoryService = mock(InventoryService.class);
        probeService = mock(ProbeService.class);
        PrometheusClient prometheusClient = mock(PrometheusClient.class);
        AuditService auditService = mock(AuditService.class);
        PlatformMetricsService metricsService = mock(PlatformMetricsService.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        InfraCareProperties props =
                new InfraCareProperties(
                        true,
                        "",
                        "http://localhost:8080",
                        "../../deploy/recovery-actions.yml",
                        "../../demo/runbooks",
                        "",
                        null,
                        null,
                        new InfraCareProperties.RecoveryProperties(true, 15, 2, 0),
                        null,
                        null,
                        null,
                        null);
        ActionCatalogueService catalogueService = new ActionCatalogueService(props);
        catalogueService.init();

        recoveryService =
                new RecoveryService(
                        taskRepository,
                        catalogueService,
                        incidentService,
                        inventoryService,
                        probeService,
                        prometheusClient,
                        auditService,
                        metricsService,
                        props,
                        publisher,
                        Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC));

        incidentId = UUID.randomUUID();
        serviceId = UUID.randomUUID();
    }

    @Test
    void rejectsActionNotAllowlistedForService() {
        IncidentEntity inc =
                new IncidentEntity(
                        incidentId,
                        "INC-0001",
                        UUID.randomUUID(),
                        serviceId,
                        "Down",
                        null,
                        Severity.CRITICAL,
                        Priority.P1,
                        IncidentStatus.ACKNOWLEDGED,
                        IncidentSource.ALERT,
                        "k",
                        null,
                        "system",
                        Instant.now(),
                        Instant.now().plusSeconds(600),
                        Instant.now().plusSeconds(3600),
                        Map.of(),
                        Instant.now());
        ServiceEntity svc =
                new ServiceEntity(
                        serviceId,
                        inc.getCustomerId(),
                        null,
                        "nw-orders-db",
                        "Orders DB",
                        ServiceType.DATABASE,
                        "demo",
                        null,
                        HealthCheckType.TCP,
                        "nw-orders-db:5432",
                        "nw-orders-db",
                        Criticality.CRITICAL,
                        null,
                        List.of(),
                        null,
                        "ACTIVE",
                        Instant.now());

        when(incidentService.requireIncident(incidentId)).thenReturn(inc);
        when(inventoryService.requireService(serviceId)).thenReturn(svc);

        assertThatThrownBy(
                        () ->
                                recoveryService.requestRecovery(
                                        incidentId,
                                        "restart-nginx-demo",
                                        "try wrong action",
                                        UUID.randomUUID(),
                                        "e.eng"))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("NOT_ALLOWLISTED");
    }

    @Test
    void enforcesFourEyesApprovalAndVerificationFailureReturnsToInvestigating() {
        UUID requester = UUID.randomUUID();
        UUID lead = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        WorkerTaskEntity task =
                new WorkerTaskEntity(
                        taskId,
                        "REC-0001",
                        WorkerTaskType.RECOVERY_ACTION,
                        incidentId,
                        serviceId,
                        "restart-nginx-demo",
                        WorkerTaskStatus.REQUESTED,
                        "fix",
                        requester,
                        Instant.now(),
                        "c1");

        when(taskRepository.findById(taskId)).thenReturn(Optional.of(task));
        when(taskRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(taskRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> recoveryService.approveRecovery(taskId, requester, "e.eng"))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("FOUR_EYES_VIOLATION");

        WorkerTaskEntity approved = recoveryService.approveRecovery(taskId, lead, "e.lead");
        assertThat(approved.getStatus()).isEqualTo(WorkerTaskStatus.APPROVED);

        // Simulate worker execution followed by failed health probe (Scenario G)
        approved.setStatus(WorkerTaskStatus.EXECUTED);
        IncidentEntity inc =
                new IncidentEntity(
                        incidentId,
                        "INC-0001",
                        UUID.randomUUID(),
                        serviceId,
                        "Down",
                        null,
                        Severity.CRITICAL,
                        Priority.P1,
                        IncidentStatus.RECOVERING,
                        IncidentSource.ALERT,
                        "k",
                        null,
                        "system",
                        Instant.now(),
                        Instant.now().plusSeconds(600),
                        Instant.now().plusSeconds(3600),
                        Map.of(),
                        Instant.now());
        ServiceEntity svc =
                new ServiceEntity(
                        serviceId,
                        inc.getCustomerId(),
                        null,
                        "nw-storefront",
                        "Storefront",
                        ServiceType.WEB,
                        "demo",
                        null,
                        HealthCheckType.HTTP,
                        "http://nw-storefront:8080/healthz",
                        "nw-storefront",
                        Criticality.CRITICAL,
                        null,
                        List.of(),
                        null,
                        "ACTIVE",
                        Instant.now());
        when(inventoryService.requireService(serviceId)).thenReturn(svc);
        when(incidentService.requireIncident(incidentId)).thenReturn(inc);
        when(probeService.check(svc))
                .thenReturn(
                        new ProbeService.ProbeResult(true, false, null, 5L, "Connection refused"));

        recoveryService.verifyExecutedTask(approved);

        assertThat(approved.getStatus()).isEqualTo(WorkerTaskStatus.VERIFICATION_FAILED);
    }
}
