package com.infracare.api.ticket.domain;

import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.ticket.persistence.KnowledgeArticleEntity;
import com.infracare.api.ticket.persistence.KnowledgeArticleRepository;
import com.infracare.api.ticket.persistence.SupportTicketEntity;
import com.infracare.api.ticket.persistence.SupportTicketRepository;
import com.infracare.api.ticket.persistence.TicketIncidentEntity;
import com.infracare.api.ticket.persistence.TicketIncidentRepository;
import com.infracare.api.ticket.persistence.TicketNoteEntity;
import com.infracare.api.ticket.persistence.TicketNoteRepository;
import com.infracare.contracts.ActorType;
import com.infracare.contracts.Priority;
import com.infracare.contracts.TicketStatus;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketService {

    private final SupportTicketRepository ticketRepository;
    private final TicketIncidentRepository ticketIncidentRepository;
    private final TicketNoteRepository ticketNoteRepository;
    private final KnowledgeArticleRepository knowledgeRepository;
    private final InventoryService inventoryService;
    private final IncidentService incidentService;
    private final AuditService auditService;
    private final Clock clock;

    public TicketService(
            SupportTicketRepository ticketRepository,
            TicketIncidentRepository ticketIncidentRepository,
            TicketNoteRepository ticketNoteRepository,
            KnowledgeArticleRepository knowledgeRepository,
            InventoryService inventoryService,
            IncidentService incidentService,
            AuditService auditService,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.ticketIncidentRepository = ticketIncidentRepository;
        this.ticketNoteRepository = ticketNoteRepository;
        this.knowledgeRepository = knowledgeRepository;
        this.inventoryService = inventoryService;
        this.incidentService = incidentService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<SupportTicketEntity> searchTickets(
            UUID customerId, TicketStatus status, String query, Pageable pageable) {
        if (query != null && !query.isBlank() && customerId == null && status == null) {
            return ticketRepository.fullTextSearch(query.trim(), pageable);
        }
        Specification<SupportTicketEntity> spec =
                (root, q, cb) -> {
                    List<Predicate> preds = new ArrayList<>();
                    if (customerId != null) {
                        preds.add(cb.equal(root.get("customerId"), customerId));
                    }
                    if (status != null) {
                        preds.add(cb.equal(root.get("status"), status));
                    }
                    if (query != null && !query.isBlank()) {
                        String like = "%" + query.trim().toLowerCase() + "%";
                        preds.add(
                                cb.or(
                                        cb.like(cb.lower(root.get("reference")), like),
                                        cb.like(cb.lower(root.get("subject")), like)));
                    }
                    return cb.and(preds.toArray(Predicate[]::new));
                };
        return ticketRepository.findAll(spec, pageable);
    }

    @Transactional(readOnly = true)
    public SupportTicketEntity requireTicket(UUID id) {
        return ticketRepository
                .findById(id)
                .orElseThrow(
                        () ->
                                new DomainException(
                                        HttpStatus.NOT_FOUND,
                                        "TICKET_NOT_FOUND",
                                        "Ticket not found: " + id));
    }

    @Transactional
    public SupportTicketEntity createTicket(
            UUID customerId,
            UUID serviceId,
            String subject,
            String description,
            String category,
            Priority priority,
            UUID reporterId,
            String actorUsername) {
        inventoryService.requireCustomer(customerId);
        if (serviceId != null) {
            inventoryService.requireService(serviceId);
        }
        Instant now = clock.instant();
        String ref = String.format("TKT-%04d", ticketRepository.nextReferenceNumber());
        SupportTicketEntity entity =
                new SupportTicketEntity(
                        UUID.randomUUID(),
                        ref,
                        customerId,
                        serviceId,
                        subject.trim(),
                        description.trim(),
                        category.trim(),
                        priority,
                        TicketStatus.NEW,
                        reporterId,
                        now);
        SupportTicketEntity saved = ticketRepository.save(entity);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "TICKET_CREATED",
                "SUPPORT_TICKET",
                saved.getId().toString(),
                null,
                Map.of("reference", saved.getReference(), "priority", priority.name()));
        return saved;
    }

    @Transactional
    public SupportTicketEntity updateTicket(
            UUID id,
            TicketStatus status,
            Priority priority,
            UUID assigneeId,
            String resolutionNotes,
            String actorUsername) {
        SupportTicketEntity entity = requireTicket(id);
        Instant now = clock.instant();
        if (status != null) {
            entity.setStatus(status);
            if ((status == TicketStatus.RESOLVED || status == TicketStatus.CLOSED)
                    && entity.getResolvedAt() == null) {
                entity.setResolvedAt(now);
            }
        }
        if (priority != null) {
            entity.setPriority(priority);
        }
        if (assigneeId != null) {
            entity.setAssigneeId(assigneeId);
        }
        if (resolutionNotes != null) {
            entity.setResolutionNotes(resolutionNotes.trim());
        }
        entity.setUpdatedAt(now);
        SupportTicketEntity saved = ticketRepository.save(entity);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "TICKET_UPDATED",
                "SUPPORT_TICKET",
                saved.getId().toString(),
                null,
                Map.of("reference", saved.getReference(), "status", saved.getStatus().name()));
        return saved;
    }

    @Transactional
    public TicketNoteEntity addNote(
            UUID ticketId, UUID authorId, String authorUsername, String body) {
        SupportTicketEntity ticket = requireTicket(ticketId);
        Instant now = clock.instant();
        TicketNoteEntity note =
                ticketNoteRepository.save(
                        new TicketNoteEntity(
                                UUID.randomUUID(), ticketId, authorId, body.trim(), now));
        ticket.setUpdatedAt(now);
        ticketRepository.save(ticket);
        auditService.record(
                ActorType.USER,
                authorUsername,
                "TICKET_NOTE_ADDED",
                "SUPPORT_TICKET",
                ticketId.toString(),
                null,
                Map.of("reference", ticket.getReference()));
        return note;
    }

    @Transactional(readOnly = true)
    public List<TicketNoteEntity> listNotes(UUID ticketId) {
        requireTicket(ticketId);
        return ticketNoteRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
    }

    @Transactional
    public void linkIncident(UUID ticketId, UUID incidentId, String actorUsername) {
        SupportTicketEntity ticket = requireTicket(ticketId);
        incidentService.requireIncident(incidentId);
        TicketIncidentEntity.Id id = new TicketIncidentEntity.Id(ticketId, incidentId);
        if (!ticketIncidentRepository.existsById(id)) {
            ticketIncidentRepository.save(new TicketIncidentEntity(ticketId, incidentId));
            incidentService.addLink(incidentId, "TICKET", ticketId, "TICKET", actorUsername);
            auditService.record(
                    ActorType.USER,
                    actorUsername,
                    "TICKET_INCIDENT_LINKED",
                    "SUPPORT_TICKET",
                    ticketId.toString(),
                    incidentId,
                    Map.of("ticketReference", ticket.getReference()));
        }
    }

    @Transactional(readOnly = true)
    public List<UUID> listLinkedIncidentIds(UUID ticketId) {
        requireTicket(ticketId);
        return ticketIncidentRepository.findByIdTicketId(ticketId).stream()
                .map(ti -> ti.getId().getIncidentId())
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<KnowledgeArticleEntity> searchKnowledge(String query, Pageable pageable) {
        if (query != null && !query.isBlank()) {
            return knowledgeRepository.fullTextSearch(query.trim(), pageable);
        }
        return knowledgeRepository.findAllByOrderByUpdatedAtDesc(pageable);
    }

    @Transactional(readOnly = true)
    public KnowledgeArticleEntity requireArticle(UUID id) {
        return knowledgeRepository
                .findById(id)
                .orElseThrow(
                        () ->
                                new DomainException(
                                        HttpStatus.NOT_FOUND,
                                        "ARTICLE_NOT_FOUND",
                                        "Knowledge article not found: " + id));
    }

    @Transactional
    public KnowledgeArticleEntity createArticle(
            String title,
            String bodyMarkdown,
            List<String> tags,
            UUID authorId,
            String actorUsername) {
        Instant now = clock.instant();
        KnowledgeArticleEntity entity =
                new KnowledgeArticleEntity(
                        UUID.randomUUID(), title.trim(), bodyMarkdown, tags, authorId, now);
        KnowledgeArticleEntity saved = knowledgeRepository.save(entity);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "KNOWLEDGE_ARTICLE_CREATED",
                "KNOWLEDGE_ARTICLE",
                saved.getId().toString(),
                null,
                Map.of("title", saved.getTitle()));
        return saved;
    }

    @Transactional
    public KnowledgeArticleEntity updateArticle(
            UUID id, String title, String bodyMarkdown, List<String> tags, String actorUsername) {
        KnowledgeArticleEntity entity = requireArticle(id);
        Instant now = clock.instant();
        if (title != null && !title.isBlank()) {
            entity.setTitle(title.trim());
        }
        if (bodyMarkdown != null && !bodyMarkdown.isBlank()) {
            entity.setBodyMarkdown(bodyMarkdown);
        }
        if (tags != null) {
            entity.setTags(tags);
        }
        entity.setLastReviewedAt(now);
        entity.setUpdatedAt(now);
        KnowledgeArticleEntity saved = knowledgeRepository.save(entity);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "KNOWLEDGE_ARTICLE_UPDATED",
                "KNOWLEDGE_ARTICLE",
                saved.getId().toString(),
                null,
                Map.of("title", saved.getTitle()));
        return saved;
    }
}
