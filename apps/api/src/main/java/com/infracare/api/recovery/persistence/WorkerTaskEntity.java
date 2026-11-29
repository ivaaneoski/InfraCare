package com.infracare.api.recovery.persistence;

import com.infracare.contracts.WorkerTaskStatus;
import com.infracare.contracts.WorkerTaskType;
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
@Table(name = "worker_task")
public class WorkerTaskEntity {

    @Id private UUID id;

    @Column(name = "reference", nullable = false, unique = true, length = 24)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "task_type", nullable = false, length = 32)
    private WorkerTaskType taskType;

    @Column(name = "incident_id")
    private UUID incidentId;

    @Column(name = "service_id", nullable = false)
    private UUID serviceId;

    @Column(name = "action_id", nullable = false, length = 64)
    private String actionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private WorkerTaskStatus status;

    @Column(name = "reason")
    private String reason;

    @Column(name = "requested_by")
    private UUID requestedBy;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "approval_expires_at")
    private Instant approvalExpiresAt;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    @Column(name = "claimed_by", length = 128)
    private String claimedBy;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "execution_result", columnDefinition = "jsonb")
    private Map<String, Object> executionResult;

    @Column(name = "verification_result", length = 32)
    private String verificationResult;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "verification_detail", columnDefinition = "jsonb")
    private Map<String, Object> verificationDetail;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected WorkerTaskEntity() {}

    public WorkerTaskEntity(
            UUID id,
            String reference,
            WorkerTaskType taskType,
            UUID incidentId,
            UUID serviceId,
            String actionId,
            WorkerTaskStatus status,
            String reason,
            UUID requestedBy,
            Instant requestedAt,
            String correlationId) {
        this.id = id;
        this.reference = reference;
        this.taskType = taskType;
        this.incidentId = incidentId;
        this.serviceId = serviceId;
        this.actionId = actionId;
        this.status = status;
        this.reason = reason;
        this.requestedBy = requestedBy;
        this.requestedAt = requestedAt;
        this.correlationId = correlationId;
    }

    public UUID getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public WorkerTaskType getTaskType() {
        return taskType;
    }

    public UUID getIncidentId() {
        return incidentId;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    public String getActionId() {
        return actionId;
    }

    public WorkerTaskStatus getStatus() {
        return status;
    }

    public void setStatus(WorkerTaskStatus status) {
        this.status = status;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public UUID getRequestedBy() {
        return requestedBy;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    public void setApprovedBy(UUID approvedBy) {
        this.approvedBy = approvedBy;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public void setApprovedAt(Instant approvedAt) {
        this.approvedAt = approvedAt;
    }

    public Instant getApprovalExpiresAt() {
        return approvalExpiresAt;
    }

    public void setApprovalExpiresAt(Instant approvalExpiresAt) {
        this.approvalExpiresAt = approvalExpiresAt;
    }

    public Instant getClaimedAt() {
        return claimedAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(Instant finishedAt) {
        this.finishedAt = finishedAt;
    }

    public Map<String, Object> getExecutionResult() {
        return executionResult;
    }

    public void setExecutionResult(Map<String, Object> executionResult) {
        this.executionResult = executionResult;
    }

    public String getVerificationResult() {
        return verificationResult;
    }

    public void setVerificationResult(String verificationResult) {
        this.verificationResult = verificationResult;
    }

    public Map<String, Object> getVerificationDetail() {
        return verificationDetail;
    }

    public void setVerificationDetail(Map<String, Object> verificationDetail) {
        this.verificationDetail = verificationDetail;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public long getVersion() {
        return version;
    }
}
