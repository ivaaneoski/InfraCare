package com.infracare.api.report.domain;

import com.infracare.api.alerting.domain.PrometheusClient;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.inventory.persistence.SloTargetEntity;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.Severity;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private final IncidentService incidentService;
    private final InventoryService inventoryService;
    private final PrometheusClient prometheusClient;
    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public ReportService(
            IncidentService incidentService,
            InventoryService inventoryService,
            PrometheusClient prometheusClient,
            JdbcTemplate jdbcTemplate,
            Clock clock) {
        this.incidentService = incidentService;
        this.inventoryService = inventoryService;
        this.prometheusClient = prometheusClient;
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public IncidentSummaryReport incidentSummary(UUID customerId, int windowDays) {
        Instant now = clock.instant();
        Instant after = now.minus(Duration.ofDays(Math.max(1, windowDays)));
        List<IncidentEntity> incidents =
                incidentService
                        .search(
                                new IncidentService.IncidentFilter(
                                        customerId,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        after,
                                        null,
                                        null),
                                PageRequest.of(0, 1000))
                        .getContent();

        Map<IncidentStatus, Long> byStatus = new LinkedHashMap<>();
        for (IncidentStatus st : IncidentStatus.values()) {
            byStatus.put(st, 0L);
        }
        Map<Severity, Long> bySeverity = new LinkedHashMap<>();
        for (Severity sev : Severity.values()) {
            bySeverity.put(sev, 0L);
        }
        List<Long> ttaSeconds = new ArrayList<>();
        List<Long> ttrSeconds = new ArrayList<>();

        for (IncidentEntity inc : incidents) {
            byStatus.merge(inc.getStatus(), 1L, Long::sum);
            bySeverity.merge(inc.getSeverity(), 1L, Long::sum);
            if (inc.getAcknowledgedAt() != null) {
                ttaSeconds.add(
                        Math.max(
                                0L,
                                Duration.between(inc.getDetectedAt(), inc.getAcknowledgedAt())
                                        .getSeconds()));
            }
            if (inc.getResolvedAt() != null) {
                ttrSeconds.add(
                        Math.max(
                                0L,
                                Duration.between(inc.getDetectedAt(), inc.getResolvedAt())
                                        .getSeconds()));
            }
        }

        return new IncidentSummaryReport(
                incidents.size(),
                byStatus,
                bySeverity,
                mean(ttaSeconds),
                median(ttaSeconds),
                ttaSeconds.size(),
                mean(ttrSeconds),
                median(ttrSeconds),
                ttrSeconds.size(),
                windowDays + "d",
                "MTTA and MTTR computed from stored detectedAt, acknowledgedAt, and resolvedAt timestamps (only incidents with relevant timestamps included).");
    }

    @Transactional(readOnly = true)
    public RecoverySummaryReport recoverySummary(int windowDays) {
        Instant after = clock.instant().minus(Duration.ofDays(Math.max(1, windowDays)));
        List<Map<String, Object>> rows =
                jdbcTemplate.queryForList(
                        """
                        SELECT action_id, status, requested_at, finished_at
                        FROM worker_task
                        WHERE task_type = 'RECOVERY_ACTION'
                          AND requested_at >= ?
                        """,
                        Timestamp.from(after));

        Map<String, Long> byOutcome = new LinkedHashMap<>();
        Map<String, Long> byAction = new LinkedHashMap<>();
        List<Long> verifiedDurations = new ArrayList<>();

        for (Map<String, Object> r : rows) {
            String status = String.valueOf(r.get("status"));
            String action = String.valueOf(r.get("action_id"));
            byOutcome.merge(status, 1L, Long::sum);
            byAction.merge(action, 1L, Long::sum);
            if ("VERIFIED".equals(status)
                    && r.get("requested_at") instanceof Timestamp req
                    && r.get("finished_at") instanceof Timestamp fin) {
                verifiedDurations.add(
                        Math.max(
                                0L,
                                Duration.between(req.toInstant(), fin.toInstant()).getSeconds()));
            }
        }

        return new RecoverySummaryReport(
                rows.size(),
                byOutcome,
                byAction,
                mean(verifiedDurations),
                verifiedDurations.size(),
                windowDays + "d",
                "Computed from worker_task rows of type RECOVERY_ACTION within the requested window.");
    }

    @Transactional(readOnly = true)
    public List<NoisyAlertItem> noisyAlerts(int windowDays) {
        Instant after = clock.instant().minus(Duration.ofDays(Math.max(1, windowDays)));
        return jdbcTemplate.query(
                """
                SELECT alert_name,
                       COUNT(*) AS total_events,
                       COUNT(DISTINCT service_id) AS affected_services
                FROM alert_event
                WHERE received_at >= ?
                  AND mapping_status = 'MAPPED'
                GROUP BY alert_name
                ORDER BY total_events DESC
                LIMIT 20
                """,
                (rs, rn) ->
                        new NoisyAlertItem(
                                rs.getString("alert_name"),
                                rs.getLong("total_events"),
                                rs.getLong("affected_services")),
                Timestamp.from(after));
    }

    @Transactional(readOnly = true)
    public AvailabilityReport availabilityReport(UUID customerId, String window) {
        String promWindow = normalizeWindow(window);
        List<ServiceEntity> services =
                customerId == null
                        ? inventoryService.allServices()
                        : inventoryService.listServicesForCustomer(customerId);
        Map<UUID, CustomerEntity> customers = new LinkedHashMap<>();
        inventoryService.allCustomers().forEach(c -> customers.put(c.getId(), c));
        Map<UUID, SloTargetEntity> sloTargets = new LinkedHashMap<>();
        inventoryService.allSloTargets().forEach(s -> sloTargets.put(s.getServiceId(), s));

        Map<String, Double> avgSuccess = new LinkedHashMap<>();
        for (PrometheusClient.VectorSample s :
                prometheusClient.queryVector("avg_over_time(probe_success[" + promWindow + "])")) {
            String svc = s.labels().get("service");
            if (svc != null) {
                avgSuccess.put(svc, s.value());
            }
        }
        Map<String, Double> sampleCounts = new LinkedHashMap<>();
        for (PrometheusClient.VectorSample s :
                prometheusClient.queryVector(
                        "count_over_time(probe_success[" + promWindow + "])")) {
            String svc = s.labels().get("service");
            if (svc != null) {
                sampleCounts.put(svc, s.value());
            }
        }

        List<ServiceAvailabilityItem> items = new ArrayList<>();
        for (ServiceEntity svc : services) {
            CustomerEntity cust = customers.get(svc.getCustomerId());
            Double ratio = avgSuccess.get(svc.getServiceKey());
            Double count = sampleCounts.get(svc.getServiceKey());
            Double availabilityPct = ratio == null ? null : Math.round(ratio * 100000.0) / 1000.0;
            double dataHours =
                    count == null ? 0.0 : Math.round((count * 15.0 / 3600.0) * 100.0) / 100.0;

            SloTargetEntity slo = sloTargets.get(svc.getId());
            Double targetPct;
            if (slo != null) {
                targetPct = Double.valueOf(slo.getTargetPercent().doubleValue());
            } else if ("PLATFORM".equals(svc.getServiceType().name())) {
                targetPct = null;
            } else {
                targetPct = 99.5;
            }
            Double errorBudgetRemainingPct = null;
            String sloStatus = "NO_SLO";
            if (targetPct != null && availabilityPct != null) {
                double allowedError = Math.max(0.0001, 100.0 - targetPct);
                double actualError = Math.max(0.0, 100.0 - availabilityPct);
                errorBudgetRemainingPct =
                        Math.round(((allowedError - actualError) / allowedError) * 1000.0) / 10.0;
                sloStatus = availabilityPct >= targetPct ? "MEETING" : "BREACHED";
            } else if (targetPct != null) {
                sloStatus = "NO_DATA";
            }

            items.add(
                    new ServiceAvailabilityItem(
                            svc.getId(),
                            cust == null ? "" : cust.getCustomerKey(),
                            cust == null ? "" : cust.getName(),
                            svc.getServiceKey(),
                            svc.getName(),
                            availabilityPct,
                            dataHours,
                            targetPct,
                            errorBudgetRemainingPct,
                            sloStatus));
        }

        return new AvailabilityReport(
                promWindow,
                "Synthetic probe availability computed via Prometheus avg_over_time(probe_success["
                        + promWindow
                        + "]). Data hours derived from sample count at 15s scrape interval.",
                items);
    }

    @Transactional(readOnly = true)
    public ServiceAvailabilityItem serviceAvailability(UUID serviceId, String window) {
        ServiceEntity svc = inventoryService.requireService(serviceId);
        AvailabilityReport report = availabilityReport(svc.getCustomerId(), window);
        return report.services().stream()
                .filter(s -> s.serviceId().equals(serviceId))
                .findFirst()
                .orElseThrow();
    }

    public static String normalizeWindow(String window) {
        if ("24h".equalsIgnoreCase(window) || "1d".equalsIgnoreCase(window)) {
            return "24h";
        }
        if ("30d".equalsIgnoreCase(window)) {
            return "30d";
        }
        return "7d";
    }

    private Double mean(List<Long> values) {
        if (values.isEmpty()) {
            return null;
        }
        double sum = 0;
        for (long v : values) {
            sum += v;
        }
        return Math.round((sum / values.size()) * 10.0) / 10.0;
    }

    private Double median(List<Long> values) {
        if (values.isEmpty()) {
            return null;
        }
        List<Long> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int mid = sorted.size() / 2;
        if (sorted.size() % 2 == 1) {
            return (double) sorted.get(mid);
        }
        return (sorted.get(mid - 1) + sorted.get(mid)) / 2.0;
    }

    public record IncidentSummaryReport(
            long totalIncidents,
            Map<IncidentStatus, Long> byStatus,
            Map<Severity, Long> bySeverity,
            Double meanMttaSeconds,
            Double medianMttaSeconds,
            int mttaSampleSize,
            Double meanMttrSeconds,
            Double medianMttrSeconds,
            int mttrSampleSize,
            String window,
            String method) {}

    public record RecoverySummaryReport(
            long totalTasks,
            Map<String, Long> byOutcome,
            Map<String, Long> byAction,
            Double meanVerifiedSeconds,
            int verifiedSampleSize,
            String window,
            String method) {}

    public record NoisyAlertItem(String alertName, long totalEvents, long affectedServices) {}

    public record ServiceAvailabilityItem(
            UUID serviceId,
            String customerKey,
            String customerName,
            String serviceKey,
            String serviceName,
            Double availabilityPercent,
            double dataHoursAvailable,
            Double sloTargetPercent,
            Double errorBudgetRemainingPercent,
            String sloStatus) {}

    public record AvailabilityReport(
            String window, String method, List<ServiceAvailabilityItem> services) {}
}
