package com.infracare.api.review.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "post_incident_review")
public class PostIncidentReviewEntity {

    @Id private UUID id;

    @Column(name = "incident_id", nullable = false, unique = true)
    private UUID incidentId;

    @Column(name = "draft_markdown", nullable = false)
    private String draftMarkdown;

    @Column(name = "impact")
    private String impact;

    @Column(name = "root_cause")
    private String rootCause;

    @Column(name = "went_well")
    private String wentWell;

    @Column(name = "improvements")
    private String improvements;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "action_items", nullable = false, columnDefinition = "jsonb")
    private List<String> actionItems;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "author_id")
    private UUID authorId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "finalized_at")
    private Instant finalizedAt;

    protected PostIncidentReviewEntity() {}

    public PostIncidentReviewEntity(
            UUID id,
            UUID incidentId,
            String draftMarkdown,
            List<String> actionItems,
            String status,
            UUID authorId,
            Instant now) {
        this.id = id;
        this.incidentId = incidentId;
        this.draftMarkdown = draftMarkdown;
        this.actionItems = actionItems == null ? List.of() : List.copyOf(actionItems);
        this.status = status;
        this.authorId = authorId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getIncidentId() {
        return incidentId;
    }

    public String getDraftMarkdown() {
        return draftMarkdown;
    }

    public void setDraftMarkdown(String draftMarkdown) {
        this.draftMarkdown = draftMarkdown;
    }

    public String getImpact() {
        return impact;
    }

    public void setImpact(String impact) {
        this.impact = impact;
    }

    public String getRootCause() {
        return rootCause;
    }

    public void setRootCause(String rootCause) {
        this.rootCause = rootCause;
    }

    public String getWentWell() {
        return wentWell;
    }

    public void setWentWell(String wentWell) {
        this.wentWell = wentWell;
    }

    public String getImprovements() {
        return improvements;
    }

    public void setImprovements(String improvements) {
        this.improvements = improvements;
    }

    public List<String> getActionItems() {
        return actionItems;
    }

    public void setActionItems(List<String> actionItems) {
        this.actionItems = actionItems == null ? List.of() : List.copyOf(actionItems);
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public UUID getAuthorId() {
        return authorId;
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

    public Instant getFinalizedAt() {
        return finalizedAt;
    }

    public void setFinalizedAt(Instant finalizedAt) {
        this.finalizedAt = finalizedAt;
    }
}
