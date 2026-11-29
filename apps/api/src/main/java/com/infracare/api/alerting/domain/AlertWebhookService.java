package com.infracare.api.alerting.domain;

import com.infracare.api.alerting.persistence.AlertEventEntity;
import com.infracare.api.alerting.persistence.AlertEventRepository;
import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.domain.PlatformMetricsService;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.incident.persistence.IncidentRepository;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.maintenance.domain.MaintenanceService;
import com.infracare.contracts.ActorType;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.Severity;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AlertWebhookService {

    private static final Instant ALERTMANAGER_ZERO_TIME = Instant.parse("0001-01-01T00:00:00Z");

    private final AlertEventRepository alertEventRepository;
    private final InventoryService inventoryService;
    private final IncidentService incidentService;
    private final IncidentRepository incidentRepository;
    private final MaintenanceService maintenanceService;
    private final AuditService auditService;
    private final PlatformMetricsService metricsService;
    private final InfraCareProperties properties;
    private final TransactionTemplate requiresNewTx;
    private final Clock clock;

    public AlertWebhookService(
            AlertEventRepository alertEventRepository,
            InventoryService inventoryService,
            IncidentService incidentService,
            IncidentRepository incidentRepository,
            MaintenanceService maintenanceService,
            AuditService auditService,
            PlatformMetricsService metricsService,
            InfraCareProperties properties,
            PlatformTransactionManager txManager,
            Clock clock) {
        this.alertEventRepository = alertEventRepository;
        this.inventoryService = inventoryService;
        this.incidentService = incidentService;
        this.incidentRepository = incidentRepository;
        this.maintenanceService = maintenanceService;
        this.auditService = auditService;
        this.metricsService = metricsService;
        this.properties = properties;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    public WebhookIngestSummary processPayload(AlertmanagerPayload payload) {
        if (payload == null || !"4".equals(payload.version()) || payload.alerts() == null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_WEBHOOK_PAYLOAD",
                    "Payload must have version '4' and non-null alerts array");
        }
        if (payload.alerts().size() > 100) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "TOO_MANY_ALERTS",
                    "Maximum 100 alerts allowed per webhook batch");
        }

        Timer.Sample timerSample = metricsService.startWebhookTimer();
        int accepted = 0;
        int duplicate = 0;
        int rejected = 0;
        try {
            for (AlertItem alert : payload.alerts()) {
                AlertOutcome outcome = processSingleAlertIsolated(alert);
                switch (outcome) {
                    case ACCEPTED -> {
                        accepted++;
                        metricsService.recordWebhookReceived("accepted");
                    }
                    case DUPLICATE -> {
                        duplicate++;
                        metricsService.recordWebhookReceived("duplicate");
                    }
                    case REJECTED -> {
                        rejected++;
                        metricsService.recordWebhookReceived("rejected");
                    }
                }
            }
        } finally {
            metricsService.stopWebhookTimer(timerSample);
        }
        return new WebhookIngestSummary(accepted, duplicate, rejected);
    }

    @Transactional(readOnly = true)
    public Page<AlertEventEntity> listAlerts(String mappingStatus, Pageable pageable) {
        if (mappingStatus != null && !mappingStatus.isBlank()) {
            return alertEventRepository.findByMappingStatusOrderByReceivedAtDesc(
                    mappingStatus.trim(), pageable);
        }
        return alertEventRepository.findAllByOrderByReceivedAtDesc(pageable);
    }

    private AlertOutcome processSingleAlertIsolated(AlertItem item) {
        try {
            AlertOutcome outcome = requiresNewTx.execute(status -> processSingleAlert(item));
            return outcome != null ? outcome : AlertOutcome.REJECTED;
        } catch (DataIntegrityViolationException ex) {
            // Concurrent duplicate alert_event insert or concurrent active incident insert
            AlertOutcome retryOutcome =
                    requiresNewTx.execute(status -> handleConcurrentConflict(item));
            return retryOutcome != null ? retryOutcome : AlertOutcome.DUPLICATE;
        }
    }

    private AlertOutcome processSingleAlert(AlertItem item) {
        if (item == null
                || item.fingerprint() == null
                || item.fingerprint().isBlank()
                || item.status() == null
                || item.startsAt() == null) {
            return AlertOutcome.REJECTED;
        }
        String status = item.status().trim().toLowerCase(Locale.ROOT);
        if (!"firing".equals(status) && !"resolved".equals(status)) {
            return AlertOutcome.REJECTED;
        }
        Map<String, String> labels = item.labels() == null ? Map.of() : item.labels();
        Map<String, String> annotations =
                item.annotations() == null ? Map.of() : item.annotations();
        String alertName = labels.getOrDefault("alertname", "UnknownAlert");
        Severity severity = parseSeverity(labels.get("severity"));
        Instant startsAt = item.startsAt();
        Instant endsAt = normalizeEndsAt(item.endsAt());
        Instant now = clock.instant();

        // Check idempotent redelivery first
        if (alertEventRepository
                .findDuplicate(item.fingerprint(), status, startsAt, endsAt)
                .isPresent()) {
            return AlertOutcome.DUPLICATE;
        }

        // Resolve customer & service strictly against inventory
        String customerKey = labels.get("customer");
        String serviceKey = labels.get("service");
        Optional<CustomerEntity> customerOpt = inventoryService.findCustomerByKey(customerKey);
        Optional<ServiceEntity> serviceOpt =
                customerOpt.flatMap(
                        c -> inventoryService.findServiceByCustomerAndKey(c.getId(), serviceKey));

        if (customerOpt.isEmpty() || serviceOpt.isEmpty()) {
            AlertEventEntity unmapped =
                    new AlertEventEntity(
                            UUID.randomUUID(),
                            item.fingerprint(),
                            customerOpt.map(CustomerEntity::getId).orElse(null),
                            null,
                            alertName,
                            severity.name(),
                            status,
                            "UNMAPPED",
                            annotations.get("summary"),
                            annotations.get("description"),
                            labels,
                            annotations,
                            startsAt,
                            endsAt,
                            now,
                            item.generatorURL());
            alertEventRepository.saveAndFlush(unmapped);
            auditService.record(
                    ActorType.ALERTMANAGER,
                    "alertmanager",
                    "ALERT_UNMAPPED",
                    "ALERT_EVENT",
                    unmapped.getId().toString(),
                    null,
                    Map.of(
                            "alertName",
                            alertName,
                            "customerLabel",
                            String.valueOf(customerKey),
                            "serviceLabel",
                            String.valueOf(serviceKey)));
            return AlertOutcome.REJECTED;
        }

        CustomerEntity customer = customerOpt.get();
        ServiceEntity service = serviceOpt.get();

        // Check maintenance window
        if (maintenanceService.isServiceInMaintenance(customer.getId(), service.getId(), now)) {
            AlertEventEntity suppressed =
                    new AlertEventEntity(
                            UUID.randomUUID(),
                            item.fingerprint(),
                            customer.getId(),
                            service.getId(),
                            alertName,
                            severity.name(),
                            status,
                            "SUPPRESSED_MAINTENANCE",
                            annotations.get("summary"),
                            annotations.get("description"),
                            labels,
                            annotations,
                            startsAt,
                            endsAt,
                            now,
                            item.generatorURL());
            alertEventRepository.saveAndFlush(suppressed);
            auditService.record(
                    ActorType.ALERTMANAGER,
                    "alertmanager",
                    "ALERT_SUPPRESSED_MAINTENANCE",
                    "ALERT_EVENT",
                    suppressed.getId().toString(),
                    null,
                    Map.of(
                            "alertName",
                            alertName,
                            "customerKey",
                            customer.getCustomerKey(),
                            "serviceKey",
                            service.getServiceKey()));
            return AlertOutcome.ACCEPTED;
        }

        AlertEventEntity mapped =
                new AlertEventEntity(
                        UUID.randomUUID(),
                        item.fingerprint(),
                        customer.getId(),
                        service.getId(),
                        alertName,
                        severity.name(),
                        status,
                        "MAPPED",
                        annotations.get("summary"),
                        annotations.get("description"),
                        labels,
                        annotations,
                        startsAt,
                        endsAt,
                        now,
                        item.generatorURL());
        alertEventRepository.saveAndFlush(mapped);

        String dedupeKey =
                customer.getCustomerKey() + "|" + service.getServiceKey() + "|" + alertName;
        if ("firing".equals(status)) {
            Optional<IncidentEntity> active = incidentRepository.findActiveByDedupeKey(dedupeKey);
            if (active.isPresent()) {
                incidentService.recordAlertRefired(active.get(), severity, now);
            } else {
                int reopenMinutes =
                        properties.incident() != null
                                ? properties.incident().reopenWindowMinutes()
                                : 10;
                Instant cutoff = now.minus(Duration.ofMinutes(reopenMinutes));
                Optional<IncidentEntity> recentlyResolved =
                        incidentRepository
                                .findTopByDedupeKeyAndStatusAndResolvedAtAfterOrderByResolvedAtDesc(
                                        dedupeKey, IncidentStatus.RESOLVED, cutoff);
                if (recentlyResolved.isPresent()) {
                    incidentService.reopenFromAlert(recentlyResolved.get(), severity, now);
                } else {
                    String title =
                            annotations.getOrDefault(
                                    "summary", alertName + " on " + service.getServiceKey());
                    String description = annotations.get("description");
                    incidentService.createFromAlert(
                            customer.getId(),
                            service.getId(),
                            title,
                            description,
                            severity,
                            dedupeKey,
                            startsAt,
                            labels);
                }
            }
        } else {
            incidentRepository
                    .findActiveByDedupeKey(dedupeKey)
                    .ifPresent(
                            inc ->
                                    incidentService.recordAlertResolved(
                                            inc, endsAt != null ? endsAt : now));
        }

        return AlertOutcome.ACCEPTED;
    }

    private AlertOutcome handleConcurrentConflict(AlertItem item) {
        if (item == null) {
            return AlertOutcome.REJECTED;
        }
        String status = item.status() == null ? "" : item.status().trim().toLowerCase(Locale.ROOT);
        Instant endsAt = normalizeEndsAt(item.endsAt());
        if (alertEventRepository
                .findDuplicate(item.fingerprint(), status, item.startsAt(), endsAt)
                .isPresent()) {
            return AlertOutcome.DUPLICATE;
        }
        Map<String, String> labels = item.labels() == null ? Map.of() : item.labels();
        String dedupeKey =
                labels.getOrDefault("customer", "")
                        + "|"
                        + labels.getOrDefault("service", "")
                        + "|"
                        + labels.getOrDefault("alertname", "UnknownAlert");
        Optional<IncidentEntity> active = incidentRepository.findActiveByDedupeKey(dedupeKey);
        if (active.isPresent() && "firing".equals(status)) {
            incidentService.recordAlertRefired(
                    active.get(), parseSeverity(labels.get("severity")), clock.instant());
            return AlertOutcome.ACCEPTED;
        }
        return AlertOutcome.DUPLICATE;
    }

    private Instant normalizeEndsAt(Instant endsAt) {
        if (endsAt == null || !endsAt.isAfter(ALERTMANAGER_ZERO_TIME)) {
            return null;
        }
        return endsAt;
    }

    private Severity parseSeverity(String raw) {
        if (raw == null || raw.isBlank()) {
            return Severity.MEDIUM;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "CRITICAL" -> Severity.CRITICAL;
            case "HIGH" -> Severity.HIGH;
            case "MEDIUM", "WARNING" -> Severity.MEDIUM;
            case "LOW" -> Severity.LOW;
            case "INFO", "NONE" -> Severity.INFO;
            default -> Severity.MEDIUM;
        };
    }

    public enum AlertOutcome {
        ACCEPTED,
        DUPLICATE,
        REJECTED
    }

    public record AlertmanagerPayload(
            String version,
            String status,
            Map<String, String> groupLabels,
            Map<String, String> commonLabels,
            String externalURL,
            List<AlertItem> alerts) {}

    public record AlertItem(
            String status,
            Map<String, String> labels,
            Map<String, String> annotations,
            Instant startsAt,
            Instant endsAt,
            String generatorURL,
            String fingerprint) {}

    public record WebhookIngestSummary(int accepted, int duplicate, int rejected) {}
}
