package com.infracare.api.maintenance.domain;

import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.maintenance.persistence.MaintenanceWindowEntity;
import com.infracare.api.maintenance.persistence.MaintenanceWindowRepository;
import com.infracare.contracts.ActorType;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MaintenanceService {

    private final MaintenanceWindowRepository repository;
    private final InventoryService inventoryService;
    private final IncidentService incidentService;
    private final AlertmanagerClient alertmanagerClient;
    private final AuditService auditService;
    private final Clock clock;

    public MaintenanceService(
            MaintenanceWindowRepository repository,
            InventoryService inventoryService,
            IncidentService incidentService,
            AlertmanagerClient alertmanagerClient,
            AuditService auditService,
            Clock clock) {
        this.repository = repository;
        this.inventoryService = inventoryService;
        this.incidentService = incidentService;
        this.alertmanagerClient = alertmanagerClient;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<MaintenanceWindowEntity> listAll() {
        return repository.findAllByOrderByStartsAtDesc();
    }

    @Transactional(readOnly = true)
    public boolean isServiceInMaintenance(UUID customerId, UUID serviceId, Instant at) {
        return !repository.findActiveForService(customerId, serviceId, at).isEmpty();
    }

    @Transactional
    public MaintenanceWindowEntity create(
            String scope,
            UUID customerId,
            UUID serviceId,
            Instant startsAt,
            Instant endsAt,
            String reason,
            UUID actorId,
            String actorUsername) {
        if (!endsAt.isAfter(startsAt)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_WINDOW_RANGE",
                    "Maintenance window endsAt must be after startsAt");
        }
        CustomerEntity customer = inventoryService.requireCustomer(customerId);
        String serviceKey = null;
        if ("SERVICE".equalsIgnoreCase(scope)) {
            if (serviceId == null) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "SERVICE_REQUIRED",
                        "serviceId is required for SERVICE scope");
            }
            ServiceEntity svc = inventoryService.requireService(serviceId);
            if (!svc.getCustomerId().equals(customerId)) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "SERVICE_CUSTOMER_MISMATCH",
                        "Service does not belong to customer");
            }
            serviceKey = svc.getServiceKey();
        } else if (!"CUSTOMER".equalsIgnoreCase(scope)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST, "INVALID_SCOPE", "Scope must be SERVICE or CUSTOMER");
        }

        String silenceId =
                alertmanagerClient
                        .createSilence(
                                customer.getCustomerKey(),
                                serviceKey,
                                startsAt,
                                endsAt,
                                actorUsername,
                                reason)
                        .orElse(null);

        MaintenanceWindowEntity entity =
                new MaintenanceWindowEntity(
                        UUID.randomUUID(),
                        scope.toUpperCase(),
                        customerId,
                        serviceId,
                        startsAt,
                        endsAt,
                        reason.trim(),
                        actorId,
                        silenceId,
                        "ACTIVE",
                        clock.instant());
        MaintenanceWindowEntity saved = repository.save(entity);

        if (!startsAt.isAfter(clock.instant())) {
            incidentService.pauseSlaForServices(affectedServiceIds(saved));
        }

        auditService.record(
                ActorType.USER,
                actorUsername,
                "MAINTENANCE_WINDOW_CREATED",
                "MAINTENANCE_WINDOW",
                saved.getId().toString(),
                null,
                Map.of(
                        "scope",
                        saved.getScope(),
                        "customerKey",
                        customer.getCustomerKey(),
                        "silenceId",
                        silenceId == null ? "none" : silenceId));
        return saved;
    }

    @Transactional
    public MaintenanceWindowEntity cancel(UUID id, String actorUsername) {
        MaintenanceWindowEntity entity =
                repository
                        .findById(id)
                        .orElseThrow(
                                () ->
                                        new DomainException(
                                                HttpStatus.NOT_FOUND,
                                                "MAINTENANCE_NOT_FOUND",
                                                "Maintenance window not found: " + id));
        if (!"ACTIVE".equals(entity.getStatus())) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TRANSITION",
                    "Maintenance window is already " + entity.getStatus());
        }
        entity.setStatus("CANCELLED");
        entity.setCancelledAt(clock.instant());
        MaintenanceWindowEntity saved = repository.save(entity);
        alertmanagerClient.deleteSilence(entity.getAlertmanagerSilenceId());
        incidentService.resumeSlaForServices(affectedServiceIds(saved));
        auditService.record(
                ActorType.USER,
                actorUsername,
                "MAINTENANCE_WINDOW_CANCELLED",
                "MAINTENANCE_WINDOW",
                saved.getId().toString(),
                null,
                Map.of("silenceId", String.valueOf(entity.getAlertmanagerSilenceId())));
        return saved;
    }

    @Scheduled(fixedDelay = 30000)
    @Transactional
    public void syncSlaPausesAndExpirations() {
        Instant now = clock.instant();
        for (MaintenanceWindowEntity window :
                repository.findByStatusOrderByStartsAtDesc("ACTIVE")) {
            if (now.isAfter(window.getEndsAt())) {
                window.setStatus("EXPIRED");
                repository.save(window);
                incidentService.resumeSlaForServices(affectedServiceIds(window));
            } else if (!now.isBefore(window.getStartsAt())) {
                incidentService.pauseSlaForServices(affectedServiceIds(window));
            }
        }
    }

    private List<UUID> affectedServiceIds(MaintenanceWindowEntity window) {
        if ("SERVICE".equals(window.getScope()) && window.getServiceId() != null) {
            return List.of(window.getServiceId());
        }
        return inventoryService.listServicesForCustomer(window.getCustomerId()).stream()
                .map(ServiceEntity::getId)
                .toList();
    }
}
