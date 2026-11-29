package com.infracare.api.incident.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "incident_link")
public class IncidentLinkEntity {

    @Id private UUID id;

    @Column(name = "incident_id", nullable = false)
    private UUID incidentId;

    @Column(name = "linked_type", nullable = false, length = 16)
    private String linkedType;

    @Column(name = "linked_id", nullable = false)
    private UUID linkedId;

    @Column(name = "link_type", nullable = false, length = 32)
    private String linkType;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected IncidentLinkEntity() {}

    public IncidentLinkEntity(
            UUID id,
            UUID incidentId,
            String linkedType,
            UUID linkedId,
            String linkType,
            Instant createdAt) {
        this.id = id;
        this.incidentId = incidentId;
        this.linkedType = linkedType;
        this.linkedId = linkedId;
        this.linkType = linkType;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getIncidentId() {
        return incidentId;
    }

    public String getLinkedType() {
        return linkedType;
    }

    public UUID getLinkedId() {
        return linkedId;
    }

    public String getLinkType() {
        return linkType;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
