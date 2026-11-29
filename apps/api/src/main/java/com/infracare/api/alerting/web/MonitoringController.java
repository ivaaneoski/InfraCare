package com.infracare.api.alerting.web;

import com.infracare.api.alerting.domain.AlertWebhookService;
import com.infracare.api.alerting.domain.PipelineWatchdogService;
import com.infracare.api.alerting.domain.PrometheusClient;
import com.infracare.api.alerting.persistence.AlertEventEntity;
import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.audit.persistence.AuditEventEntity;
import com.infracare.api.common.web.PageResponse;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.domain.SlaCalculator;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.maintenance.domain.MaintenanceService;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.ServiceHealthStatus;
import com.infracare.contracts.Severity;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class MonitoringController {

    private final AlertWebhookService webhookService;
    private final PipelineWatchdogService watchdogService;
    private final PrometheusClient prometheusClient;
    private final InventoryService inventoryService;
    private final IncidentService incidentService;
    private final MaintenanceService maintenanceService;
    private final AuditService auditService;
    private final Clock clock;

    public MonitoringController(
            AlertWebhookService webhookService,
            PipelineWatchdogService watchdogService,
            PrometheusClient prometheusClient,
            InventoryService inventoryService,
            IncidentService incidentService,
            MaintenanceService maintenanceService,
            AuditService auditService,
            Clock clock) {
        this.webhookService = webhookService;
        this.watchdogService = watchdogService;
        this.prometheusClient = prometheusClient;
        this.inventoryService = inventoryService;
        this.incidentService = incidentService;
        this.maintenanceService = maintenanceService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @GetMapping("/alerts")
    public PageResponse<AlertEventDto> listAlerts(
            @RequestParam(required = false) String mappingStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(
                webhookService
                        .listAlerts(mappingStatus, PageRequest.of(Math.max(page, 0), safeSize))
                        .map(AlertEventDto::from));
    }

    @GetMapping("/system/pipeline-status")
    public PipelineWatchdogService.PipelineStatus pipelineStatus() {
        return watchdogService.getStatus();
    }

    @GetMapping("/monitoring/summary")
    public MonitoringSummaryDto monitoringSummary() {
        List<ServiceEntity> services = inventoryService.allServices();
        List<CustomerEntity> customers = inventoryService.allCustomers();
        Map<UUID, CustomerEntity> customerMap = new HashMap<>();
        customers.forEach(c -> customerMap.put(c.getId(), c));

        Map<String, Double> probeByService = new HashMap<>();
        for (PrometheusClient.VectorSample s : prometheusClient.queryVector("probe_success")) {
            String svc = s.labels().get("service");
            if (svc != null) {
                probeByService.put(svc, s.value());
            }
        }
        Map<String, Double> upByService = new HashMap<>();
        for (PrometheusClient.VectorSample s : prometheusClient.queryVector("up")) {
            String svc = s.labels().get("service");
            if (svc != null) {
                upByService.put(svc, s.value());
            }
        }
        Map<String, Double> latencyByService = new HashMap<>();
        for (PrometheusClient.VectorSample s :
                prometheusClient.queryVector("probe_duration_seconds")) {
            String svc = s.labels().get("service");
            if (svc != null) {
                latencyByService.put(svc, s.value());
            }
        }

        List<IncidentEntity> activeIncidents = incidentService.findAllActive();
        Instant now = clock.instant();
        List<ServiceHealthItem> items = new ArrayList<>();
        for (ServiceEntity svc : services) {
            CustomerEntity cust = customerMap.get(svc.getCustomerId());
            ServiceHealthStatus health =
                    computeHealth(svc, activeIncidents, probeByService, upByService, now);
            Double lat = latencyByService.get(svc.getServiceKey());
            items.add(
                    new ServiceHealthItem(
                            svc.getId(),
                            svc.getCustomerId(),
                            cust == null ? "" : cust.getCustomerKey(),
                            cust == null ? "" : cust.getName(),
                            svc.getServiceKey(),
                            svc.getName(),
                            svc.getServiceType().name(),
                            health,
                            lat == null ? null : Math.round(lat * 10000.0) / 10.0));
        }

        return new MonitoringSummaryDto(watchdogService.getStatus(), items);
    }

    @GetMapping("/overview")
    public OverviewDto overview() {
        MonitoringSummaryDto summary = monitoringSummary();
        Map<ServiceHealthStatus, Integer> healthCounts = new EnumMap<>(ServiceHealthStatus.class);
        for (ServiceHealthStatus st : ServiceHealthStatus.values()) {
            healthCounts.put(st, 0);
        }
        for (ServiceHealthItem item : summary.services()) {
            healthCounts.merge(item.health(), 1, Integer::sum);
        }

        List<IncidentEntity> active = incidentService.findAllActive();
        Map<Severity, Integer> openBySeverity = new EnumMap<>(Severity.class);
        for (Severity sev : Severity.values()) {
            openBySeverity.put(sev, 0);
        }
        int awaitingApprovalCount = 0;
        List<SlaAlertIncident> slaAlerts = new ArrayList<>();
        for (IncidentEntity inc : active) {
            openBySeverity.merge(inc.getSeverity(), 1, Integer::sum);
            if (inc.getStatus() == IncidentStatus.AWAITING_APPROVAL) {
                awaitingApprovalCount++;
            }
            SlaCalculator.SlaStatus sla = incidentService.evaluateSla(inc);
            boolean atRiskOrBreached =
                    sla.ackState() == SlaCalculator.SlaState.AT_RISK
                            || sla.ackState() == SlaCalculator.SlaState.BREACHED
                            || sla.resolveState() == SlaCalculator.SlaState.AT_RISK
                            || sla.resolveState() == SlaCalculator.SlaState.BREACHED;
            if (atRiskOrBreached) {
                slaAlerts.add(
                        new SlaAlertIncident(
                                inc.getId(),
                                inc.getReference(),
                                inc.getTitle(),
                                inc.getPriority().name(),
                                sla.ackState().name(),
                                sla.ackRemainingSeconds(),
                                sla.resolveState().name(),
                                sla.resolveRemainingSeconds()));
            }
        }

        List<RecentActivityItem> recentActivity =
                auditService
                        .search(
                                null,
                                null,
                                null,
                                PageRequest.of(
                                        0, 15, Sort.by(Sort.Direction.DESC, "occurredAt", "id")))
                        .getContent()
                        .stream()
                        .map(RecentActivityItem::from)
                        .toList();

        return new OverviewDto(
                healthCounts,
                openBySeverity,
                awaitingApprovalCount,
                slaAlerts,
                summary.services(),
                recentActivity,
                summary.pipeline());
    }

    private ServiceHealthStatus computeHealth(
            ServiceEntity svc,
            List<IncidentEntity> activeIncidents,
            Map<String, Double> probeByService,
            Map<String, Double> upByService,
            Instant now) {
        if (maintenanceService.isServiceInMaintenance(svc.getCustomerId(), svc.getId(), now)) {
            return ServiceHealthStatus.MAINTENANCE;
        }
        boolean hasCriticalOrHigh =
                activeIncidents.stream()
                        .anyMatch(
                                i ->
                                        i.getServiceId().equals(svc.getId())
                                                && (i.getSeverity() == Severity.CRITICAL
                                                        || i.getSeverity() == Severity.HIGH));
        if (hasCriticalOrHigh) {
            return ServiceHealthStatus.UNAVAILABLE;
        }
        Double probe = probeByService.get(svc.getServiceKey());
        if (probe != null) {
            return probe >= 1.0 ? ServiceHealthStatus.HEALTHY : ServiceHealthStatus.UNAVAILABLE;
        }
        boolean hasAnyActive =
                activeIncidents.stream().anyMatch(i -> i.getServiceId().equals(svc.getId()));
        if (hasAnyActive) {
            return ServiceHealthStatus.DEGRADED;
        }
        Double up = upByService.get(svc.getServiceKey());
        if (up != null) {
            return up >= 1.0 ? ServiceHealthStatus.HEALTHY : ServiceHealthStatus.UNAVAILABLE;
        }
        return ServiceHealthStatus.UNKNOWN;
    }

    public record AlertEventDto(
            UUID id,
            String fingerprint,
            UUID customerId,
            UUID serviceId,
            String alertName,
            String severity,
            String status,
            String mappingStatus,
            String summary,
            String description,
            Map<String, String> labels,
            Map<String, String> annotations,
            Instant startsAt,
            Instant endsAt,
            Instant receivedAt) {
        public static AlertEventDto from(AlertEventEntity e) {
            return new AlertEventDto(
                    e.getId(),
                    e.getFingerprint(),
                    e.getCustomerId(),
                    e.getServiceId(),
                    e.getAlertName(),
                    e.getSeverity(),
                    e.getStatus(),
                    e.getMappingStatus(),
                    e.getSummary(),
                    e.getDescription(),
                    e.getLabels(),
                    e.getAnnotations(),
                    e.getStartsAt(),
                    e.getEndsAt(),
                    e.getReceivedAt());
        }
    }

    public record ServiceHealthItem(
            UUID serviceId,
            UUID customerId,
            String customerKey,
            String customerName,
            String serviceKey,
            String serviceName,
            String serviceType,
            ServiceHealthStatus health,
            Double lastLatencyMs) {}

    public record MonitoringSummaryDto(
            PipelineWatchdogService.PipelineStatus pipeline, List<ServiceHealthItem> services) {}

    public record SlaAlertIncident(
            UUID id,
            String reference,
            String title,
            String priority,
            String ackState,
            long ackRemainingSeconds,
            String resolveState,
            long resolveRemainingSeconds) {}

    public record RecentActivityItem(
            Long id,
            Instant occurredAt,
            String actorType,
            String actorId,
            String eventType,
            String entityType,
            String entityId,
            UUID incidentId) {
        public static RecentActivityItem from(AuditEventEntity e) {
            return new RecentActivityItem(
                    e.getId(),
                    e.getOccurredAt(),
                    e.getActorType().name(),
                    e.getActorId(),
                    e.getEventType(),
                    e.getEntityType(),
                    e.getEntityId(),
                    e.getIncidentId());
        }
    }

    public record OverviewDto(
            Map<ServiceHealthStatus, Integer> serviceHealthCounts,
            Map<Severity, Integer> openIncidentsBySeverity,
            int awaitingApprovalCount,
            List<SlaAlertIncident> slaAtRiskOrBreached,
            List<ServiceHealthItem> services,
            List<RecentActivityItem> recentActivity,
            PipelineWatchdogService.PipelineStatus pipelineStatus) {}
}
