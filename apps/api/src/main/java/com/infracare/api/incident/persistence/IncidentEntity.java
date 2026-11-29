package com.infracare.api.incident.persistence;

import com.infracare.contracts.IncidentSource;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.Priority;
import com.infracare.contracts.ResolutionType;
import com.infracare.contracts.Severity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "incident")
public class IncidentEntity {

    @Id private UUID id;

    @Column(name = "reference", nullable = false, unique = true, length = 24)
    private String reference;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "service_id", nullable = false)
    private UUID serviceId;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "description")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 16)
    private Severity severity;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 8)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private IncidentStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 16)
    private IncidentSource source;

    @Column(name = "dedupe_key")
    private String dedupeKey;

    @Column(name = "assignee_id")
    private UUID assigneeId;

    @Column(name = "reporter", nullable = false, length = 128)
    private String reporter;

    @Column(name = "detected_at", nullable = false)
    private Instant detectedAt;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(name = "alert_resolved_at")
    private Instant alertResolvedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "resolution_type", length = 32)
    private ResolutionType resolutionType;

    @Column(name = "resolution_notes")
    private String resolutionNotes;

    @Column(name = "ack_due_at")
    private Instant ackDueAt;

    @Column(name = "resolve_due_at")
    private Instant resolveDueAt;

    @Column(name = "sla_paused_seconds", nullable = false)
    private long slaPausedSeconds;

    @Column(name = "sla_paused_at")
    private Instant slaPausedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "labels", nullable = false, columnDefinition = "jsonb")
    private Map<String, String> labels;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected IncidentEntity() {}

    public IncidentEntity(
            UUID id,
            String reference,
            UUID customerId,
            UUID serviceId,
            String title,
            String description,
            Severity severity,
            Priority priority,
            IncidentStatus status,
            IncidentSource source,
            String dedupeKey,
            UUID assigneeId,
            String reporter,
            Instant detectedAt,
            Instant ackDueAt,
            Instant resolveDueAt,
            Map<String, String> labels,
            Instant now) {
        this.id = id;
        this.reference = reference;
        this.customerId = customerId;
        this.serviceId = serviceId;
        this.title = title;
        this.description = description;
        this.severity = severity;
        this.priority = priority;
        this.status = status;
        this.source = source;
        this.dedupeKey = dedupeKey;
        this.assigneeId = assigneeId;
        this.reporter = reporter;
        this.detectedAt = detectedAt;
        this.lastSeenAt = detectedAt;
        this.ackDueAt = ackDueAt;
        this.resolveDueAt = resolveDueAt;
        this.labels = labels == null ? Map.of() : Map.copyOf(labels);
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Severity getSeverity() {
        return severity;
    }

    public void setSeverity(Severity severity) {
        this.severity = severity;
    }

    public Priority getPriority() {
        return priority;
    }

    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    public IncidentStatus getStatus() {
        return status;
    }

    public void setStatus(IncidentStatus status) {
        this.status = status;
    }

    public IncidentSource getSource() {
        return source;
    }

    public String getDedupeKey() {
        return dedupeKey;
    }

    public UUID getAssigneeId() {
        return assigneeId;
    }

    public void setAssigneeId(UUID assigneeId) {
        this.assigneeId = assigneeId;
    }

    public String getReporter() {
        return reporter;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }

    public Instant getAcknowledgedAt() {
        return acknowledgedAt;
    }

    public void setAcknowledgedAt(Instant acknowledgedAt) {
        this.acknowledgedAt = acknowledgedAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public void setResolvedAt(Instant resolvedAt) {
        this.resolvedAt = resolvedAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public void setClosedAt(Instant closedAt) {
        this.closedAt = closedAt;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public Instant getAlertResolvedAt() {
        return alertResolvedAt;
    }

    public void setAlertResolvedAt(Instant alertResolvedAt) {
        this.alertResolvedAt = alertResolvedAt;
    }

    public ResolutionType getResolutionType() {
        return resolutionType;
    }

    public void setResolutionType(ResolutionType resolutionType) {
        this.resolutionType = resolutionType;
    }

    public String getResolutionNotes() {
        return resolutionNotes;
    }

    public void setResolutionNotes(String resolutionNotes) {
        this.resolutionNotes = resolutionNotes;
    }

    public Instant getAckDueAt() {
        return ackDueAt;
    }

    public void setAckDueAt(Instant ackDueAt) {
        this.ackDueAt = ackDueAt;
    }

    public Instant getResolveDueAt() {
        return resolveDueAt;
    }

    public void setResolveDueAt(Instant resolveDueAt) {
        this.resolveDueAt = resolveDueAt;
    }

    public long getSlaPausedSeconds() {
        return slaPausedSeconds;
    }

    public void setSlaPausedSeconds(long slaPausedSeconds) {
        this.slaPausedSeconds = slaPausedSeconds;
    }

    public Instant getSlaPausedAt() {
        return slaPausedAt;
    }

    public void setSlaPausedAt(Instant slaPausedAt) {
        this.slaPausedAt = slaPausedAt;
    }

    public Map<String, String> getLabels() {
        return labels;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
