package com.infracare.api.alerting.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "pipeline_heartbeat")
public class PipelineHeartbeatEntity {

    @Id private Integer id;

    @Column(name = "last_received_at", nullable = false)
    private Instant lastReceivedAt;

    protected PipelineHeartbeatEntity() {}

    public PipelineHeartbeatEntity(Integer id, Instant lastReceivedAt) {
        this.id = id;
        this.lastReceivedAt = lastReceivedAt;
    }

    public Integer getId() {
        return id;
    }

    public Instant getLastReceivedAt() {
        return lastReceivedAt;
    }

    public void setLastReceivedAt(Instant lastReceivedAt) {
        this.lastReceivedAt = lastReceivedAt;
    }
}
