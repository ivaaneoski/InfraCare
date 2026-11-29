package com.infracare.api.inventory.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "slo_target")
public class SloTargetEntity {

    @Id
    @Column(name = "service_id")
    private UUID serviceId;

    @Column(name = "target_percent", nullable = false, precision = 6, scale = 3)
    private BigDecimal targetPercent;

    @Column(name = "window_days", nullable = false)
    private int windowDays;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SloTargetEntity() {}

    public SloTargetEntity(
            UUID serviceId, BigDecimal targetPercent, int windowDays, Instant updatedAt) {
        this.serviceId = serviceId;
        this.targetPercent = targetPercent;
        this.windowDays = windowDays;
        this.updatedAt = updatedAt;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    public BigDecimal getTargetPercent() {
        return targetPercent;
    }

    public void setTargetPercent(BigDecimal targetPercent) {
        this.targetPercent = targetPercent;
    }

    public int getWindowDays() {
        return windowDays;
    }

    public void setWindowDays(int windowDays) {
        this.windowDays = windowDays;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
