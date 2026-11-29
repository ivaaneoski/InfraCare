package com.infracare.api.incident.web;

import com.infracare.api.common.web.PageResponse;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.domain.SlaCalculator;
import com.infracare.api.incident.persistence.IncidentCommentEntity;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.incident.persistence.IncidentLinkEntity;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.security.domain.InfraCareUserDetails;
import com.infracare.contracts.IncidentSource;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.Priority;
import com.infracare.contracts.Severity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/incidents")
public class IncidentController {

    private final IncidentService incidentService;
    private final InventoryService inventoryService;

    public IncidentController(IncidentService incidentService, InventoryService inventoryService) {
        this.incidentService = incidentService;
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public PageResponse<IncidentDto> list(
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) UUID serviceId,
            @RequestParam(required = false) List<IncidentStatus> status,
            @RequestParam(required = false) List<Severity> severity,
            @RequestParam(required = false) List<Priority> priority,
            @RequestParam(required = false) IncidentSource source,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) Boolean unassigned,
            @RequestParam(required = false) Boolean activeOnly,
            @RequestParam(required = false) Instant detectedAfter,
            @RequestParam(required = false) Instant detectedBefore,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(defaultValue = "updatedAt,desc") String sort) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        Sort springSort = parseSort(sort);
        IncidentService.IncidentFilter filter =
                new IncidentService.IncidentFilter(
                        customerId,
                        serviceId,
                        status,
                        severity,
                        priority,
                        source,
                        assigneeId,
                        unassigned,
                        activeOnly,
                        detectedAfter,
                        detectedBefore,
                        q);
        return PageResponse.from(
                incidentService
                        .search(filter, PageRequest.of(Math.max(page, 0), safeSize, springSort))
                        .map(this::toDto));
    }

    @GetMapping("/{id}")
    public IncidentDto get(@PathVariable UUID id) {
        return toDto(incidentService.requireIncident(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ENGINEER')")
    public IncidentDto create(
            @Valid @RequestBody CreateIncidentRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return toDto(
                incidentService.createManual(
                        request.customerId(),
                        request.serviceId(),
                        request.title(),
                        request.description(),
                        request.severity(),
                        request.priority(),
                        actor.getUsername()));
    }

    @PostMapping("/{id}/acknowledge")
    @PreAuthorize("hasRole('ENGINEER')")
    public IncidentDto acknowledge(
            @PathVariable UUID id, @AuthenticationPrincipal InfraCareUserDetails actor) {
        return toDto(incidentService.acknowledge(id, actor.getId(), actor.getUsername()));
    }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasRole('ENGINEER')")
    public IncidentDto assign(
            @PathVariable UUID id,
            @Valid @RequestBody AssignRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return toDto(incidentService.assign(id, request.assigneeId(), actor.getUsername()));
    }

    @PostMapping("/{id}/priority")
    @PreAuthorize("hasRole('ENGINEER')")
    public IncidentDto changePriority(
            @PathVariable UUID id,
            @Valid @RequestBody PriorityRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return toDto(incidentService.changePriority(id, request.priority(), actor.getUsername()));
    }

    @PostMapping("/{id}/transition")
    @PreAuthorize("hasRole('ENGINEER')")
    public IncidentDto transition(
            @PathVariable UUID id,
            @Valid @RequestBody TransitionRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return toDto(
                incidentService.transitionManual(
                        id,
                        request.targetStatus(),
                        request.resolutionNotes(),
                        actor.getId(),
                        actor.getUsername()));
    }

    @GetMapping("/{id}/comments")
    public List<CommentDto> listComments(@PathVariable UUID id) {
        return incidentService.listComments(id).stream().map(CommentDto::from).toList();
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ENGINEER')")
    public CommentDto addComment(
            @PathVariable UUID id,
            @Valid @RequestBody AddCommentRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return CommentDto.from(
                incidentService.addComment(id, actor.getId(), actor.getUsername(), request.body()));
    }

    @GetMapping("/{id}/links")
    public List<LinkDto> listLinks(@PathVariable UUID id) {
        return incidentService.listLinks(id).stream().map(LinkDto::from).toList();
    }

    @PostMapping("/{id}/links")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ENGINEER')")
    public LinkDto addLink(
            @PathVariable UUID id,
            @Valid @RequestBody AddLinkRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return LinkDto.from(
                incidentService.addLink(
                        id,
                        request.linkedType(),
                        request.linkedId(),
                        request.linkType(),
                        actor.getUsername()));
    }

    @GetMapping("/{id}/timeline")
    public List<IncidentService.TimelineItem> timeline(@PathVariable UUID id) {
        return incidentService.getTimeline(id);
    }

    @GetMapping("/{id}/impact")
    public ImpactDto impact(@PathVariable UUID id) {
        IncidentService.ImpactSummary summary = incidentService.getImpact(id);
        return new ImpactDto(
                summary.upstreamCauses().stream().map(this::toDto).toList(),
                summary.downstreamServices().stream()
                        .map(s -> new AffectedServiceDto(s.getId(), s.getServiceKey(), s.getName()))
                        .toList(),
                summary.downstreamIncidents().stream().map(this::toDto).toList());
    }

    private IncidentDto toDto(IncidentEntity e) {
        CustomerEntity customer = inventoryService.requireCustomer(e.getCustomerId());
        ServiceEntity service = inventoryService.requireService(e.getServiceId());
        SlaCalculator.SlaStatus sla = incidentService.evaluateSla(e);
        return new IncidentDto(
                e.getId(),
                e.getReference(),
                e.getCustomerId(),
                customer.getCustomerKey(),
                customer.getName(),
                e.getServiceId(),
                service.getServiceKey(),
                service.getName(),
                e.getTitle(),
                e.getDescription(),
                e.getSeverity(),
                e.getPriority(),
                e.getStatus(),
                e.getSource(),
                e.getDedupeKey(),
                e.getAssigneeId(),
                e.getReporter(),
                e.getDetectedAt(),
                e.getAcknowledgedAt(),
                e.getResolvedAt(),
                e.getClosedAt(),
                e.getLastSeenAt(),
                e.getResolutionType() == null ? null : e.getResolutionType().name(),
                e.getResolutionNotes(),
                e.getAckDueAt(),
                e.getResolveDueAt(),
                sla.ackState().name(),
                sla.ackRemainingSeconds(),
                sla.resolveState().name(),
                sla.resolveRemainingSeconds(),
                e.getLabels(),
                e.getVersion(),
                e.getCreatedAt(),
                e.getUpdatedAt());
    }

    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "updatedAt");
        }
        String[] parts = sort.split(",");
        String field =
                switch (parts[0].trim()) {
                    case "detectedAt", "severity", "priority", "status", "reference", "createdAt" ->
                            parts[0].trim();
                    default -> "updatedAt";
                };
        Sort.Direction dir =
                parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim())
                        ? Sort.Direction.ASC
                        : Sort.Direction.DESC;
        return Sort.by(dir, field);
    }

    public record CreateIncidentRequest(
            @NotNull UUID customerId,
            @NotNull UUID serviceId,
            @NotBlank @Size(max = 255) String title,
            @Size(max = 4000) String description,
            @NotNull Severity severity,
            Priority priority) {}

    public record AssignRequest(UUID assigneeId) {}

    public record PriorityRequest(@NotNull Priority priority) {}

    public record TransitionRequest(
            @NotNull IncidentStatus targetStatus, @Size(max = 2000) String resolutionNotes) {}

    public record AddCommentRequest(@NotBlank @Size(max = 4000) String body) {}

    public record AddLinkRequest(
            @NotBlank String linkedType, @NotNull UUID linkedId, @NotBlank String linkType) {}

    public record CommentDto(
            UUID id, UUID incidentId, UUID authorId, String body, Instant createdAt) {
        public static CommentDto from(IncidentCommentEntity e) {
            return new CommentDto(
                    e.getId(), e.getIncidentId(), e.getAuthorId(), e.getBody(), e.getCreatedAt());
        }
    }

    public record LinkDto(
            UUID id,
            UUID incidentId,
            String linkedType,
            UUID linkedId,
            String linkType,
            Instant createdAt) {
        public static LinkDto from(IncidentLinkEntity e) {
            return new LinkDto(
                    e.getId(),
                    e.getIncidentId(),
                    e.getLinkedType(),
                    e.getLinkedId(),
                    e.getLinkType(),
                    e.getCreatedAt());
        }
    }

    public record AffectedServiceDto(UUID id, String serviceKey, String name) {}

    public record ImpactDto(
            List<IncidentDto> upstreamCauses,
            List<AffectedServiceDto> downstreamServices,
            List<IncidentDto> downstreamIncidents) {}

    public record IncidentDto(
            UUID id,
            String reference,
            UUID customerId,
            String customerKey,
            String customerName,
            UUID serviceId,
            String serviceKey,
            String serviceName,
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
            Instant acknowledgedAt,
            Instant resolvedAt,
            Instant closedAt,
            Instant lastSeenAt,
            String resolutionType,
            String resolutionNotes,
            Instant ackDueAt,
            Instant resolveDueAt,
            String ackSlaState,
            long ackRemainingSeconds,
            String resolveSlaState,
            long resolveRemainingSeconds,
            Map<String, String> labels,
            long version,
            Instant createdAt,
            Instant updatedAt) {}
}
