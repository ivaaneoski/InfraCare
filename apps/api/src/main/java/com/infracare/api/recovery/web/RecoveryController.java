package com.infracare.api.recovery.web;

import com.infracare.api.recovery.domain.ActionCatalogueService;
import com.infracare.api.recovery.domain.RecoveryService;
import com.infracare.api.recovery.persistence.WorkerTaskEntity;
import com.infracare.api.security.domain.InfraCareUserDetails;
import com.infracare.contracts.RecoveryActionDefinition;
import com.infracare.contracts.WorkerTaskStatus;
import com.infracare.contracts.WorkerTaskType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class RecoveryController {

    private final RecoveryService recoveryService;
    private final ActionCatalogueService catalogueService;

    public RecoveryController(
            RecoveryService recoveryService, ActionCatalogueService catalogueService) {
        this.recoveryService = recoveryService;
        this.catalogueService = catalogueService;
    }

    @GetMapping("/recovery/actions")
    public Collection<RecoveryActionDefinition> listActions() {
        return catalogueService.allActions();
    }

    @GetMapping("/recovery-requests/pending")
    public List<RecoveryTaskDto> listPending() {
        return recoveryService.listPendingApprovals().stream().map(RecoveryTaskDto::from).toList();
    }

    @GetMapping("/incidents/{incidentId}/recovery-requests")
    public List<RecoveryTaskDto> listForIncident(@PathVariable UUID incidentId) {
        return recoveryService.listForIncident(incidentId).stream()
                .map(RecoveryTaskDto::from)
                .toList();
    }

    @PostMapping("/incidents/{incidentId}/recovery-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ENGINEER')")
    public RecoveryTaskDto request(
            @PathVariable UUID incidentId,
            @Valid @RequestBody RequestRecoveryBody body,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return RecoveryTaskDto.from(
                recoveryService.requestRecovery(
                        incidentId,
                        body.actionId(),
                        body.reason(),
                        actor.getId(),
                        actor.getUsername()));
    }

    @GetMapping("/recovery-requests/{id}")
    public RecoveryTaskDto get(@PathVariable UUID id) {
        return RecoveryTaskDto.from(recoveryService.requireTask(id));
    }

    @PostMapping("/recovery-requests/{id}/approve")
    @PreAuthorize("hasRole('LEAD')")
    public RecoveryTaskDto approve(
            @PathVariable UUID id, @AuthenticationPrincipal InfraCareUserDetails actor) {
        return RecoveryTaskDto.from(
                recoveryService.approveRecovery(id, actor.getId(), actor.getUsername()));
    }

    @PostMapping("/recovery-requests/{id}/reject")
    @PreAuthorize("hasRole('LEAD')")
    public RecoveryTaskDto reject(
            @PathVariable UUID id,
            @RequestBody(required = false) RejectBody body,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return RecoveryTaskDto.from(
                recoveryService.rejectRecovery(
                        id,
                        actor.getId(),
                        actor.getUsername(),
                        body == null ? null : body.reason()));
    }

    @PostMapping("/recovery-requests/{id}/cancel")
    @PreAuthorize("hasRole('ENGINEER')")
    public RecoveryTaskDto cancel(
            @PathVariable UUID id, @AuthenticationPrincipal InfraCareUserDetails actor) {
        return RecoveryTaskDto.from(recoveryService.cancelRecovery(id, actor.getUsername()));
    }

    public record RequestRecoveryBody(
            @NotBlank @Size(max = 64) String actionId, @Size(max = 1000) String reason) {}

    public record RejectBody(@Size(max = 1000) String reason) {}

    public record RecoveryTaskDto(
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
            UUID approvedBy,
            Instant approvedAt,
            Instant approvalExpiresAt,
            Instant startedAt,
            Instant finishedAt,
            Map<String, Object> executionResult,
            String verificationResult,
            Map<String, Object> verificationDetail) {
        public static RecoveryTaskDto from(WorkerTaskEntity e) {
            return new RecoveryTaskDto(
                    e.getId(),
                    e.getReference(),
                    e.getTaskType(),
                    e.getIncidentId(),
                    e.getServiceId(),
                    e.getActionId(),
                    e.getStatus(),
                    e.getReason(),
                    e.getRequestedBy(),
                    e.getRequestedAt(),
                    e.getApprovedBy(),
                    e.getApprovedAt(),
                    e.getApprovalExpiresAt(),
                    e.getStartedAt(),
                    e.getFinishedAt(),
                    e.getExecutionResult(),
                    e.getVerificationResult(),
                    e.getVerificationDetail());
        }
    }
}
