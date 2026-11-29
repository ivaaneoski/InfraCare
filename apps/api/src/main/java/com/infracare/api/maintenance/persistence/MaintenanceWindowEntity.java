package com.infracare.api.maintenance.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "maintenance_window")
public class MaintenanceWindowEntity {

    @Id private UUID id;

    @Column(name = "scope", nullable = false, length = 16)
    private String scope;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "service_id")
    private UUID serviceId;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "reason", nullable = false)
    private String reason;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "alertmanager_silence_id", length = 128)
    private String alertmanagerSilenceId;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    protected MaintenanceWindowEntity() {}

    public MaintenanceWindowEntity(
            UUID id,
            String scope,
            UUID customerId,
            UUID serviceId,
            Instant startsAt,
            Instant endsAt,
            String reason,
            UUID createdBy,
            String alertmanagerSilenceId,
            String status,
            Instant createdAt) {
        this.id = id;
        this.scope = scope;
        this.customerId = customerId;
        this.serviceId = serviceId;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.reason = reason;
        this.createdBy = createdBy;
        this.alertmanagerSilenceId = alertmanagerSilenceId;
        this.status = status;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getScope() {
        return scope;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public String getReason() {
        return reason;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public String getAlertmanagerSilenceId() {
        return alertmanagerSilenceId;
    }

    public void setAlertmanagerSilenceId(String alertmanagerSilenceId) {
        this.alertmanagerSilenceId = alertmanagerSilenceId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(Instant cancelledAt) {
        this.cancelledAt = cancelledAt;
    }
}
