package com.infracare.api.incident.persistence;

import com.infracare.contracts.Priority;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "sla_policy")
public class SlaPolicyEntity {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "priority", length = 8)
    private Priority priority;

    @Column(name = "ack_minutes", nullable = false)
    private int ackMinutes;

    @Column(name = "resolve_minutes", nullable = false)
    private int resolveMinutes;

    @Column(name = "is_sample", nullable = false)
    private boolean sample;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SlaPolicyEntity() {}

    public SlaPolicyEntity(
            Priority priority,
            int ackMinutes,
            int resolveMinutes,
            boolean sample,
            Instant updatedAt) {
        this.priority = priority;
        this.ackMinutes = ackMinutes;
        this.resolveMinutes = resolveMinutes;
        this.sample = sample;
        this.updatedAt = updatedAt;
    }

    public Priority getPriority() {
        return priority;
    }

    public int getAckMinutes() {
        return ackMinutes;
    }

    public void setAckMinutes(int ackMinutes) {
        this.ackMinutes = ackMinutes;
    }

    public int getResolveMinutes() {
        return resolveMinutes;
    }

    public void setResolveMinutes(int resolveMinutes) {
        this.resolveMinutes = resolveMinutes;
    }

    public boolean isSample() {
        return sample;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
