package com.infracare.api.alerting;

import static org.assertj.core.api.Assertions.assertThat;

import com.infracare.api.alerting.domain.AlertWebhookService;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.incident.persistence.IncidentRepository;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.maintenance.domain.MaintenanceService;
import com.infracare.api.security.domain.UserService;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.ResolutionType;
import com.infracare.contracts.Severity;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class AlertWebhookIT {

    @Container @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17.12-alpine");

    @Autowired private AlertWebhookService webhookService;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private IncidentService incidentService;
    @Autowired private InventoryService inventoryService;
    @Autowired private MaintenanceService maintenanceService;
    @Autowired private UserService userService;

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("infracare.seed.admin-password", () -> "TestAdminPass123!");
        registry.add("infracare.seed.lead-password", () -> "TestLeadPass123!");
        registry.add("infracare.seed.engineer-password", () -> "TestEngPass123!");
        registry.add("infracare.seed.viewer-password", () -> "TestViewPass123!");
        registry.add("infracare.webhook.password", () -> "TestWebhook123!");
    }

    @Test
    void dedupeConcurrentDeliveryReopenResolveAndMaintenanceSuppression() throws Exception {
        // 1. Unmapped alert creates no incident
        var unmapped =
                new AlertWebhookService.AlertmanagerPayload(
                        "4",
                        "firing",
                        Map.of(),
                        Map.of(),
                        "http://alertmanager:9093",
                        List.of(
                                new AlertWebhookService.AlertItem(
                                        "firing",
                                        Map.of(
                                                "alertname",
                                                "ServiceEndpointDown",
                                                "customer",
                                                "unknown-cust",
                                                "service",
                                                "unknown-svc",
                                                "severity",
                                                "critical"),
                                        Map.of("summary", "Unknown down"),
                                        Instant.now().minusSeconds(60),
                                        null,
                                        "http://prom:9090",
                                        "fp-unmapped-1")));
        var unmappedRes = webhookService.processPayload(unmapped);
        assertThat(unmappedRes.rejected()).isEqualTo(1);
        assertThat(incidentRepository.findAll()).isEmpty();

        // 2. Concurrent deliveries of same firing alert -> exactly 1 active incident
        Instant t0 = Instant.now().minusSeconds(60);
        var firingPayload =
                new AlertWebhookService.AlertmanagerPayload(
                        "4",
                        "firing",
                        Map.of(),
                        Map.of(),
                        "http://alertmanager:9093",
                        List.of(
                                new AlertWebhookService.AlertItem(
                                        "firing",
                                        Map.of(
                                                "alertname",
                                                "ServiceEndpointDown",
                                                "customer",
                                                "northwind",
                                                "service",
                                                "nw-storefront",
                                                "severity",
                                                "high"),
                                        Map.of("summary", "nw-storefront is not responding"),
                                        t0,
                                        null,
                                        "http://prom:9090",
                                        "fp-nw-1")));

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch ready = new CountDownLatch(1);
        List<Future<AlertWebhookService.WebhookIngestSummary>> futures =
                List.of(
                        pool.submit(
                                () -> {
                                    ready.await();
                                    return webhookService.processPayload(firingPayload);
                                }),
                        pool.submit(
                                () -> {
                                    ready.await();
                                    return webhookService.processPayload(firingPayload);
                                }),
                        pool.submit(
                                () -> {
                                    ready.await();
                                    return webhookService.processPayload(firingPayload);
                                }));
        ready.countDown();
        for (var f : futures) {
            f.get();
        }
        pool.shutdown();

        List<IncidentEntity> incidents = incidentRepository.findAll();
        assertThat(incidents).hasSize(1);
        IncidentEntity inc = incidents.get(0);
        assertThat(inc.getSeverity()).isEqualTo(Severity.HIGH);

        // 3. Re-fire with higher severity escalates severity, does not create new incident
        var escalated =
                new AlertWebhookService.AlertmanagerPayload(
                        "4",
                        "firing",
                        Map.of(),
                        Map.of(),
                        "http://alertmanager:9093",
                        List.of(
                                new AlertWebhookService.AlertItem(
                                        "firing",
                                        Map.of(
                                                "alertname",
                                                "ServiceEndpointDown",
                                                "customer",
                                                "northwind",
                                                "service",
                                                "nw-storefront",
                                                "severity",
                                                "critical"),
                                        Map.of("summary", "nw-storefront critical"),
                                        Instant.now(),
                                        null,
                                        "http://prom:9090",
                                        "fp-nw-2")));
        webhookService.processPayload(escalated);
        IncidentEntity refreshed = incidentRepository.findById(inc.getId()).orElseThrow();
        assertThat(refreshed.getSeverity()).isEqualTo(Severity.CRITICAL);
        assertThat(incidentRepository.findAll()).hasSize(1);

        // 4. Resolved alert + stability check auto-resolves incident
        var resolved =
                new AlertWebhookService.AlertmanagerPayload(
                        "4",
                        "resolved",
                        Map.of(),
                        Map.of(),
                        "http://alertmanager:9093",
                        List.of(
                                new AlertWebhookService.AlertItem(
                                        "resolved",
                                        Map.of(
                                                "alertname",
                                                "ServiceEndpointDown",
                                                "customer",
                                                "northwind",
                                                "service",
                                                "nw-storefront",
                                                "severity",
                                                "critical"),
                                        Map.of("summary", "nw-storefront recovered"),
                                        t0,
                                        Instant.now().minusSeconds(180),
                                        "http://prom:9090",
                                        "fp-nw-2")));
        webhookService.processPayload(resolved);
        incidentService.autoResolveClearedAlerts(2);
        IncidentEntity afterResolve = incidentRepository.findById(inc.getId()).orElseThrow();
        assertThat(afterResolve.getStatus()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(afterResolve.getResolutionType()).isEqualTo(ResolutionType.AUTO_ALERT_CLEARED);

        // 5. Re-firing within reopen window reopens the incident
        var refired =
                new AlertWebhookService.AlertmanagerPayload(
                        "4",
                        "firing",
                        Map.of(),
                        Map.of(),
                        "http://alertmanager:9093",
                        List.of(
                                new AlertWebhookService.AlertItem(
                                        "firing",
                                        Map.of(
                                                "alertname",
                                                "ServiceEndpointDown",
                                                "customer",
                                                "northwind",
                                                "service",
                                                "nw-storefront",
                                                "severity",
                                                "critical"),
                                        Map.of("summary", "nw-storefront down again"),
                                        Instant.now(),
                                        null,
                                        "http://prom:9090",
                                        "fp-nw-3")));
        webhookService.processPayload(refired);
        IncidentEntity reopened = incidentRepository.findById(inc.getId()).orElseThrow();
        assertThat(reopened.getStatus()).isEqualTo(IncidentStatus.OPEN);

        // 6. Maintenance window suppresses new alerts for globex
        var globex = inventoryService.findCustomerByKey("globex").orElseThrow();
        var gxGateway =
                inventoryService
                        .findServiceByCustomerAndKey(globex.getId(), "gx-gateway")
                        .orElseThrow();
        UUID leadId = userService.findByUsername("e.lead").orElseThrow().getId();
        maintenanceService.create(
                "SERVICE",
                globex.getId(),
                gxGateway.getId(),
                Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(600),
                "Planned maintenance",
                leadId,
                "e.lead");
        var gxAlert =
                new AlertWebhookService.AlertmanagerPayload(
                        "4",
                        "firing",
                        Map.of(),
                        Map.of(),
                        "http://alertmanager:9093",
                        List.of(
                                new AlertWebhookService.AlertItem(
                                        "firing",
                                        Map.of(
                                                "alertname",
                                                "ServiceEndpointDown",
                                                "customer",
                                                "globex",
                                                "service",
                                                "gx-gateway",
                                                "severity",
                                                "critical"),
                                        Map.of("summary", "gx-gateway down during maintenance"),
                                        Instant.now(),
                                        null,
                                        "http://prom:9090",
                                        "fp-gx-1")));
        webhookService.processPayload(gxAlert);
        assertThat(incidentRepository.findAll()).hasSize(1);
    }
}
