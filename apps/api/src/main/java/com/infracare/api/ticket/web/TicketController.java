package com.infracare.api.ticket.web;

import com.infracare.api.common.web.PageResponse;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.security.domain.InfraCareUserDetails;
import com.infracare.api.ticket.domain.TicketService;
import com.infracare.api.ticket.persistence.SupportTicketEntity;
import com.infracare.api.ticket.persistence.TicketNoteEntity;
import com.infracare.contracts.Priority;
import com.infracare.contracts.TicketStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tickets")
public class TicketController {

    private final TicketService ticketService;
    private final InventoryService inventoryService;

    public TicketController(TicketService ticketService, InventoryService inventoryService) {
        this.ticketService = ticketService;
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public PageResponse<TicketDto> list(
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(
                ticketService
                        .searchTickets(
                                customerId,
                                status,
                                q,
                                PageRequest.of(
                                        Math.max(page, 0),
                                        safeSize,
                                        Sort.by(Sort.Direction.DESC, "updatedAt")))
                        .map(this::toDto));
    }

    @GetMapping("/{id}")
    public TicketDetailDto get(@PathVariable UUID id) {
        SupportTicketEntity t = ticketService.requireTicket(id);
        return new TicketDetailDto(
                toDto(t),
                ticketService.listNotes(id).stream().map(NoteDto::from).toList(),
                ticketService.listLinkedIncidentIds(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ENGINEER')")
    public TicketDto create(
            @Valid @RequestBody CreateTicketRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return toDto(
                ticketService.createTicket(
                        request.customerId(),
                        request.serviceId(),
                        request.subject(),
                        request.description(),
                        request.category(),
                        request.priority(),
                        actor.getId(),
                        actor.getUsername()));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ENGINEER')")
    public TicketDto update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTicketRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return toDto(
                ticketService.updateTicket(
                        id,
                        request.status(),
                        request.priority(),
                        request.assigneeId(),
                        request.resolutionNotes(),
                        actor.getUsername()));
    }

    @PostMapping("/{id}/notes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ENGINEER')")
    public NoteDto addNote(
            @PathVariable UUID id,
            @Valid @RequestBody AddNoteRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        return NoteDto.from(
                ticketService.addNote(id, actor.getId(), actor.getUsername(), request.body()));
    }

    @PostMapping("/{id}/incidents/{incidentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ENGINEER')")
    public void linkIncident(
            @PathVariable UUID id,
            @PathVariable UUID incidentId,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        ticketService.linkIncident(id, incidentId, actor.getUsername());
    }

    private TicketDto toDto(SupportTicketEntity t) {
        CustomerEntity cust = inventoryService.requireCustomer(t.getCustomerId());
        return new TicketDto(
                t.getId(),
                t.getReference(),
                t.getCustomerId(),
                cust.getName(),
                t.getServiceId(),
                t.getSubject(),
                t.getDescription(),
                t.getCategory(),
                t.getPriority(),
                t.getStatus(),
                t.getAssigneeId(),
                t.getReporterId(),
                t.getResolutionNotes(),
                t.getCreatedAt(),
                t.getUpdatedAt(),
                t.getResolvedAt());
    }

    public record CreateTicketRequest(
            @NotNull UUID customerId,
            UUID serviceId,
            @NotBlank @Size(max = 255) String subject,
            @NotBlank @Size(max = 4000) String description,
            @NotBlank @Size(max = 64) String category,
            @NotNull Priority priority) {}

    public record UpdateTicketRequest(
            TicketStatus status,
            Priority priority,
            UUID assigneeId,
            @Size(max = 2000) String resolutionNotes) {}

    public record AddNoteRequest(@NotBlank @Size(max = 4000) String body) {}

    public record NoteDto(UUID id, UUID ticketId, UUID authorId, String body, Instant createdAt) {
        public static NoteDto from(TicketNoteEntity e) {
            return new NoteDto(
                    e.getId(), e.getTicketId(), e.getAuthorId(), e.getBody(), e.getCreatedAt());
        }
    }

    public record TicketDto(
            UUID id,
            String reference,
            UUID customerId,
            String customerName,
            UUID serviceId,
            String subject,
            String description,
            String category,
            Priority priority,
            TicketStatus status,
            UUID assigneeId,
            UUID reporterId,
            String resolutionNotes,
            Instant createdAt,
            Instant updatedAt,
            Instant resolvedAt) {}

    public record TicketDetailDto(
            TicketDto ticket, List<NoteDto> notes, List<UUID> linkedIncidentIds) {}
}
