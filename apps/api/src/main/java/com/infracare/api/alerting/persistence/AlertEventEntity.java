package com.infracare.api.alerting.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "alert_event")
public class AlertEventEntity {

    @Id private UUID id;

    @Column(name = "fingerprint", nullable = false, length = 128)
    private String fingerprint;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "service_id")
    private UUID serviceId;

    @Column(name = "alert_name", nullable = false, length = 128)
    private String alertName;

    @Column(name = "severity", nullable = false, length = 16)
    private String severity;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "mapping_status", nullable = false, length = 32)
    private String mappingStatus;

    @Column(name = "summary")
    private String summary;

    @Column(name = "description")
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "labels", nullable = false, columnDefinition = "jsonb")
    private Map<String, String> labels;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "annotations", nullable = false, columnDefinition = "jsonb")
    private Map<String, String> annotations;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "generator_url")
    private String generatorUrl;

    protected AlertEventEntity() {}

    public AlertEventEntity(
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
            Instant receivedAt,
            String generatorUrl) {
        this.id = id;
        this.fingerprint = fingerprint;
        this.customerId = customerId;
        this.serviceId = serviceId;
        this.alertName = alertName;
        this.severity = severity;
        this.status = status;
        this.mappingStatus = mappingStatus;
        this.summary = summary;
        this.description = description;
        this.labels = labels == null ? Map.of() : Map.copyOf(labels);
        this.annotations = annotations == null ? Map.of() : Map.copyOf(annotations);
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.receivedAt = receivedAt;
        this.generatorUrl = generatorUrl;
    }

    public UUID getId() {
        return id;
    }

    public String getFingerprint() {
        return fingerprint;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    public String getAlertName() {
        return alertName;
    }

    public String getSeverity() {
        return severity;
    }

    public String getStatus() {
        return status;
    }

    public String getMappingStatus() {
        return mappingStatus;
    }

    public String getSummary() {
        return summary;
    }

    public String getDescription() {
        return description;
    }

    public Map<String, String> getLabels() {
        return labels;
    }

    public Map<String, String> getAnnotations() {
        return annotations;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public String getGeneratorUrl() {
        return generatorUrl;
    }
}
