package com.infracare.api.diagnostic.persistence;

import com.infracare.contracts.EvidenceClassification;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "diagnostic_evidence")
public class DiagnosticEvidenceEntity {

    @Id private UUID id;

    @Column(name = "incident_id", nullable = false)
    private UUID incidentId;

    @Column(name = "collector", nullable = false, length = 32)
    private String collector;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "classification", nullable = false, length = 16)
    private EvidenceClassification classification;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> payload;

    @Column(name = "collected_at", nullable = false)
    private Instant collectedAt;

    protected DiagnosticEvidenceEntity() {}

    public DiagnosticEvidenceEntity(
            UUID id,
            UUID incidentId,
            String collector,
            String name,
            EvidenceClassification classification,
            Map<String, Object> payload,
            Instant collectedAt) {
        this.id = id;
        this.incidentId = incidentId;
        this.collector = collector;
        this.name = name;
        this.classification = classification;
        this.payload = payload;
        this.collectedAt = collectedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getIncidentId() {
        return incidentId;
    }

    public String getCollector() {
        return collector;
    }

    public String getName() {
        return name;
    }

    public EvidenceClassification getClassification() {
        return classification;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }

    public Instant getCollectedAt() {
        return collectedAt;
    }
}
