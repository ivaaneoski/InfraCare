package com.infracare.api.report.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.infracare.api.alerting.domain.PrometheusClient;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.inventory.persistence.SloTargetEntity;
import com.infracare.contracts.Criticality;
import com.infracare.contracts.CustomerKind;
import com.infracare.contracts.CustomerStatus;
import com.infracare.contracts.HealthCheckType;
import com.infracare.contracts.ServiceType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ReportServiceTest {

    @Test
    void computesSyntheticAvailabilityAndErrorBudgetFromPrometheus() {
        IncidentService incidentService = mock(IncidentService.class);
        InventoryService inventoryService = mock(InventoryService.class);
        PrometheusClient prometheusClient = mock(PrometheusClient.class);
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

        UUID custId = UUID.randomUUID();
        UUID svcId = UUID.randomUUID();
        when(inventoryService.allCustomers())
                .thenReturn(
                        List.of(
                                new CustomerEntity(
                                        custId,
                                        "northwind",
                                        "Northwind",
                                        null,
                                        CustomerKind.CUSTOMER,
                                        CustomerStatus.ACTIVE,
                                        true,
                                        Instant.now())));
        when(inventoryService.allServices())
                .thenReturn(
                        List.of(
                                new ServiceEntity(
                                        svcId,
                                        custId,
                                        null,
                                        "nw-storefront",
                                        "Storefront",
                                        ServiceType.WEB,
                                        "demo",
                                        null,
                                        HealthCheckType.HTTP,
                                        "http://nw-storefront:8080/healthz",
                                        null,
                                        Criticality.CRITICAL,
                                        null,
                                        List.of(),
                                        null,
                                        "ACTIVE",
                                        Instant.now())));
        when(inventoryService.allSloTargets())
                .thenReturn(
                        List.of(
                                new SloTargetEntity(
                                        svcId, new BigDecimal("99.500"), 7, Instant.now())));

        when(prometheusClient.queryVector("avg_over_time(probe_success[7d])"))
                .thenReturn(
                        List.of(
                                new PrometheusClient.VectorSample(
                                        Map.of("service", "nw-storefront"), 0.9975)));
        when(prometheusClient.queryVector("count_over_time(probe_success[7d])"))
                .thenReturn(
                        List.of(
                                new PrometheusClient.VectorSample(
                                        Map.of("service", "nw-storefront"), 240.0)));

        ReportService service =
                new ReportService(
                        incidentService,
                        inventoryService,
                        prometheusClient,
                        jdbcTemplate,
                        Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC));

        ReportService.AvailabilityReport report = service.availabilityReport(null, "7d");
        assertThat(report.services()).hasSize(1);
        var item = report.services().get(0);
        assertThat(item.availabilityPercent()).isEqualTo(99.75);
        assertThat(item.dataHoursAvailable()).isEqualTo(1.0);
        assertThat(item.errorBudgetRemainingPercent()).isEqualTo(50.0);
        assertThat(item.sloStatus()).isEqualTo("MEETING");
    }
}
