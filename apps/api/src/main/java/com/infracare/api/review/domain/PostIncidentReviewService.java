package com.infracare.api.review.domain;

import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.diagnostic.domain.DiagnosticService;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.recovery.domain.RecoveryService;
import com.infracare.api.recovery.persistence.WorkerTaskEntity;
import com.infracare.api.review.persistence.PostIncidentReviewEntity;
import com.infracare.api.review.persistence.PostIncidentReviewRepository;
import com.infracare.contracts.ActorType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PostIncidentReviewService {

    private final PostIncidentReviewRepository repository;
    private final IncidentService incidentService;
    private final InventoryService inventoryService;
    private final RecoveryService recoveryService;
    private final DiagnosticService diagnosticService;
    private final AuditService auditService;
    private final Clock clock;

    public PostIncidentReviewService(
            PostIncidentReviewRepository repository,
            IncidentService incidentService,
            InventoryService inventoryService,
            RecoveryService recoveryService,
            DiagnosticService diagnosticService,
            AuditService auditService,
            Clock clock) {
        this.repository = repository;
        this.incidentService = incidentService;
        this.inventoryService = inventoryService;
        this.recoveryService = recoveryService;
        this.diagnosticService = diagnosticService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public PostIncidentReviewEntity getOrGenerateDraft(UUID incidentId, UUID actorId) {
        IncidentEntity incident = incidentService.requireIncident(incidentId);
        return repository
                .findByIncidentId(incidentId)
                .orElseGet(
                        () -> {
                            String draft = generateDraftMarkdown(incident);
                            Instant now = clock.instant();
                            return repository.save(
                                    new PostIncidentReviewEntity(
                                            UUID.randomUUID(),
                                            incidentId,
                                            draft,
                                            List.of(),
                                            "DRAFT",
                                            actorId,
                                            now));
                        });
    }

    @Transactional
    public PostIncidentReviewEntity update(
            UUID incidentId,
            String impact,
            String rootCause,
            String wentWell,
            String improvements,
            List<String> actionItems,
            boolean finalize,
            UUID actorId,
            String actorUsername) {
        PostIncidentReviewEntity entity = getOrGenerateDraft(incidentId, actorId);
        entity.setImpact(impact);
        entity.setRootCause(rootCause);
        entity.setWentWell(wentWell);
        entity.setImprovements(improvements);
        if (actionItems != null) {
            entity.setActionItems(actionItems);
        }
        Instant now = clock.instant();
        if (finalize) {
            entity.setStatus("FINAL");
            entity.setFinalizedAt(now);
        }
        entity.setUpdatedAt(now);
        PostIncidentReviewEntity saved = repository.save(entity);
        auditService.record(
                ActorType.USER,
                actorUsername,
                finalize ? "PIR_FINALIZED" : "PIR_UPDATED",
                "POST_INCIDENT_REVIEW",
                saved.getId().toString(),
                incidentId,
                Map.of("status", saved.getStatus()));
        return saved;
    }

    public String exportMarkdown(UUID incidentId, UUID actorId) {
        PostIncidentReviewEntity pir = getOrGenerateDraft(incidentId, actorId);
        StringBuilder sb = new StringBuilder(pir.getDraftMarkdown());
        sb.append("\n## Review Sections\n\n");
        sb.append("### Impact\n").append(nonEmpty(pir.getImpact())).append("\n\n");
        sb.append("### Root Cause\n").append(nonEmpty(pir.getRootCause())).append("\n\n");
        sb.append("### What Went Well\n").append(nonEmpty(pir.getWentWell())).append("\n\n");
        sb.append("### What To Improve\n").append(nonEmpty(pir.getImprovements())).append("\n\n");
        sb.append("### Action Items\n");
        if (pir.getActionItems().isEmpty()) {
            sb.append("- None recorded\n");
        } else {
            for (String item : pir.getActionItems()) {
                sb.append("- [ ] ").append(item).append("\n");
            }
        }
        return sb.toString();
    }

    private String generateDraftMarkdown(IncidentEntity incident) {
        CustomerEntity customer = inventoryService.requireCustomer(incident.getCustomerId());
        ServiceEntity service = inventoryService.requireService(incident.getServiceId());
        String mtta =
                incident.getAcknowledgedAt() == null
                        ? "N/A"
                        : Duration.between(incident.getDetectedAt(), incident.getAcknowledgedAt())
                                        .toSeconds()
                                + " s";
        String mttr =
                incident.getResolvedAt() == null
                        ? "N/A"
                        : Duration.between(incident.getDetectedAt(), incident.getResolvedAt())
                                        .toSeconds()
                                + " s";

        StringBuilder md = new StringBuilder();
        md.append("# Post-Incident Review: ")
                .append(incident.getReference())
                .append(" — ")
                .append(incident.getTitle())
                .append("\n\n");
        md.append("- **Customer:** ").append(customer.getName()).append("\n");
        md.append("- **Service:** ").append(service.getServiceKey()).append("\n");
        md.append("- **Severity / Priority:** ")
                .append(incident.getSeverity())
                .append(" / ")
                .append(incident.getPriority())
                .append("\n");
        md.append("- **Detected (UTC):** ").append(incident.getDetectedAt()).append("\n");
        md.append("- **MTTA:** ").append(mtta).append("\n");
        md.append("- **MTTR:** ").append(mttr).append("\n");
        md.append("- **Resolution:** ")
                .append(
                        incident.getResolutionType() == null
                                ? "Unresolved"
                                : incident.getResolutionType())
                .append("\n\n");

        md.append("## Recovery Actions\n");
        List<WorkerTaskEntity> tasks = recoveryService.listForIncident(incident.getId());
        if (tasks.isEmpty()) {
            md.append("- No automated recovery tasks executed.\n");
        } else {
            for (WorkerTaskEntity t : tasks) {
                md.append("- ")
                        .append(t.getReference())
                        .append(" (`")
                        .append(t.getActionId())
                        .append("`): status=")
                        .append(t.getStatus())
                        .append(", verification=")
                        .append(t.getVerificationResult())
                        .append("\n");
            }
        }

        md.append("\n## Diagnostic Findings\n");
        DiagnosticService.DiagnosticReport report =
                diagnosticService.getOrCollect(incident.getId(), false, "system");
        if (report.items().isEmpty()) {
            md.append("- No diagnostic findings recorded.\n");
        } else {
            for (DiagnosticService.DiagnosticItem item : report.items()) {
                md.append("- **[")
                        .append(item.classification())
                        .append("]** ")
                        .append(item.text())
                        .append("\n");
            }
        }
        return md.toString();
    }

    private String nonEmpty(String s) {
        return (s == null || s.isBlank()) ? "_Not recorded_" : s.trim();
    }
}
