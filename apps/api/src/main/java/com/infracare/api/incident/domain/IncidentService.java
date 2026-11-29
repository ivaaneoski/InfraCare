package com.infracare.api.incident.domain;

import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.audit.persistence.AuditEventEntity;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.common.domain.IncidentDomainEvent;
import com.infracare.api.incident.persistence.IncidentCommentEntity;
import com.infracare.api.incident.persistence.IncidentCommentRepository;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.incident.persistence.IncidentLinkEntity;
import com.infracare.api.incident.persistence.IncidentLinkRepository;
import com.infracare.api.incident.persistence.IncidentRepository;
import com.infracare.api.incident.persistence.SavedFilterEntity;
import com.infracare.api.incident.persistence.SavedFilterRepository;
import com.infracare.api.incident.persistence.SlaPolicyEntity;
import com.infracare.api.incident.persistence.SlaPolicyRepository;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.security.domain.UserService;
import com.infracare.contracts.ActorType;
import com.infracare.contracts.IncidentSource;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.Priority;
import com.infracare.contracts.ResolutionType;
import com.infracare.contracts.Severity;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IncidentService {

    private static final List<IncidentStatus> TERMINAL_STATUSES =
            List.of(IncidentStatus.RESOLVED, IncidentStatus.CLOSED);

    private final IncidentRepository incidentRepository;
    private final IncidentCommentRepository commentRepository;
    private final IncidentLinkRepository linkRepository;
    private final SlaPolicyRepository slaPolicyRepository;
    private final SavedFilterRepository savedFilterRepository;
    private final InventoryService inventoryService;
    private final UserService userService;
    private final AuditService auditService;
    private final SlaCalculator slaCalculator;
    private final PlatformMetricsService metricsService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public IncidentService(
            IncidentRepository incidentRepository,
            IncidentCommentRepository commentRepository,
            IncidentLinkRepository linkRepository,
            SlaPolicyRepository slaPolicyRepository,
            SavedFilterRepository savedFilterRepository,
            InventoryService inventoryService,
            UserService userService,
            AuditService auditService,
            SlaCalculator slaCalculator,
            PlatformMetricsService metricsService,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.incidentRepository = incidentRepository;
        this.commentRepository = commentRepository;
        this.linkRepository = linkRepository;
        this.slaPolicyRepository = slaPolicyRepository;
        this.savedFilterRepository = savedFilterRepository;
        this.inventoryService = inventoryService;
        this.userService = userService;
        this.auditService = auditService;
        this.slaCalculator = slaCalculator;
        this.metricsService = metricsService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<IncidentEntity> search(IncidentFilter filter, Pageable pageable) {
        Specification<IncidentEntity> spec =
                (root, query, cb) -> {
                    List<Predicate> preds = new ArrayList<>();
                    if (filter.customerId() != null) {
                        preds.add(cb.equal(root.get("customerId"), filter.customerId()));
                    }
                    if (filter.serviceId() != null) {
                        preds.add(cb.equal(root.get("serviceId"), filter.serviceId()));
                    }
                    if (filter.statuses() != null && !filter.statuses().isEmpty()) {
                        preds.add(root.get("status").in(filter.statuses()));
                    }
                    if (Boolean.TRUE.equals(filter.activeOnly())) {
                        preds.add(cb.not(root.get("status").in(TERMINAL_STATUSES)));
                    }
                    if (filter.severities() != null && !filter.severities().isEmpty()) {
                        preds.add(root.get("severity").in(filter.severities()));
                    }
                    if (filter.priorities() != null && !filter.priorities().isEmpty()) {
                        preds.add(root.get("priority").in(filter.priorities()));
                    }
                    if (filter.source() != null) {
                        preds.add(cb.equal(root.get("source"), filter.source()));
                    }
                    if (filter.assigneeId() != null) {
                        preds.add(cb.equal(root.get("assigneeId"), filter.assigneeId()));
                    }
                    if (Boolean.TRUE.equals(filter.unassigned())) {
                        preds.add(cb.isNull(root.get("assigneeId")));
                    }
                    if (filter.detectedAfter() != null) {
                        preds.add(
                                cb.greaterThanOrEqualTo(
                                        root.get("detectedAt"), filter.detectedAfter()));
                    }
                    if (filter.detectedBefore() != null) {
                        preds.add(
                                cb.lessThanOrEqualTo(
                                        root.get("detectedAt"), filter.detectedBefore()));
                    }
                    if (filter.query() != null && !filter.query().isBlank()) {
                        String q = "%" + filter.query().trim().toLowerCase(Locale.ROOT) + "%";
                        preds.add(
                                cb.or(
                                        cb.like(cb.lower(root.get("reference")), q),
                                        cb.like(cb.lower(root.get("title")), q)));
                    }
                    return cb.and(preds.toArray(Predicate[]::new));
                };
        return incidentRepository.findAll(spec, pageable);
    }

    @Transactional(readOnly = true)
    public IncidentEntity requireIncident(UUID id) {
        return incidentRepository
                .findById(id)
                .orElseThrow(
                        () ->
                                new DomainException(
                                        HttpStatus.NOT_FOUND,
                                        "INCIDENT_NOT_FOUND",
                                        "Incident not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<IncidentEntity> findAllActive() {
        return incidentRepository.findByStatusNotIn(TERMINAL_STATUSES);
    }

    @Transactional(readOnly = true)
    public List<IncidentEntity> findActiveForService(UUID serviceId) {
        return incidentRepository.findByServiceIdAndStatusNotIn(serviceId, TERMINAL_STATUSES);
    }

    @Transactional
    public IncidentEntity createManual(
            UUID customerId,
            UUID serviceId,
            String title,
            String description,
            Severity severity,
            Priority priority,
            String actorUsername) {
        inventoryService.requireCustomer(customerId);
        ServiceEntity service = inventoryService.requireService(serviceId);
        if (!service.getCustomerId().equals(customerId)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "SERVICE_CUSTOMER_MISMATCH",
                    "Service does not belong to the specified customer");
        }
        Instant now = clock.instant();
        Priority effectivePriority = priority != null ? priority : severity.defaultPriority();
        SlaPolicyEntity policy = getSlaPolicy(effectivePriority);
        String reference = formatReference(incidentRepository.nextReferenceNumber());
        IncidentEntity entity =
                new IncidentEntity(
                        UUID.randomUUID(),
                        reference,
                        customerId,
                        serviceId,
                        title.trim(),
                        description,
                        severity,
                        effectivePriority,
                        IncidentStatus.OPEN,
                        IncidentSource.MANUAL,
                        null,
                        null,
                        actorUsername,
                        now,
                        now.plus(Duration.ofMinutes(policy.getAckMinutes())),
                        now.plus(Duration.ofMinutes(policy.getResolveMinutes())),
                        Map.of(),
                        now);
        IncidentEntity saved = incidentRepository.save(entity);
        correlateWithUpstream(saved, now);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "INCIDENT_CREATED",
                "INCIDENT",
                saved.getId().toString(),
                saved.getId(),
                Map.of(
                        "reference",
                        saved.getReference(),
                        "severity",
                        saved.getSeverity().name(),
                        "source",
                        "MANUAL"));
        metricsService.refreshOpenIncidentGauges();
        eventPublisher.publishEvent(
                new IncidentDomainEvent("incident.created", saved.getId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public IncidentEntity createFromAlert(
            UUID customerId,
            UUID serviceId,
            String title,
            String description,
            Severity severity,
            String dedupeKey,
            Instant detectedAt,
            Map<String, String> labels) {
        Instant now = clock.instant();
        Instant effectiveDetected = detectedAt != null ? detectedAt : now;
        Priority priority = severity.defaultPriority();
        SlaPolicyEntity policy = getSlaPolicy(priority);
        String reference = formatReference(incidentRepository.nextReferenceNumber());
        IncidentEntity entity =
                new IncidentEntity(
                        UUID.randomUUID(),
                        reference,
                        customerId,
                        serviceId,
                        title,
                        description,
                        severity,
                        priority,
                        IncidentStatus.OPEN,
                        IncidentSource.ALERT,
                        dedupeKey,
                        null,
                        "system",
                        effectiveDetected,
                        effectiveDetected.plus(Duration.ofMinutes(policy.getAckMinutes())),
                        effectiveDetected.plus(Duration.ofMinutes(policy.getResolveMinutes())),
                        labels,
                        now);
        IncidentEntity saved = incidentRepository.saveAndFlush(entity);
        correlateWithUpstream(saved, now);
        auditService.record(
                ActorType.ALERTMANAGER,
                "alertmanager",
                "INCIDENT_CREATED",
                "INCIDENT",
                saved.getId().toString(),
                saved.getId(),
                Map.of(
                        "reference",
                        saved.getReference(),
                        "severity",
                        saved.getSeverity().name(),
                        "dedupeKey",
                        dedupeKey));
        metricsService.refreshOpenIncidentGauges();
        eventPublisher.publishEvent(
                new IncidentDomainEvent("incident.created", saved.getId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public IncidentEntity recordAlertRefired(
            IncidentEntity incident, Severity incomingSeverity, Instant seenAt) {
        Instant now = clock.instant();
        incident.setLastSeenAt(seenAt != null ? seenAt : now);
        incident.setAlertResolvedAt(null);
        boolean escalated = false;
        if (incomingSeverity != null && incomingSeverity.isHigherThan(incident.getSeverity())) {
            incident.setSeverity(incomingSeverity);
            escalated = true;
        }
        incident.setUpdatedAt(now);
        IncidentEntity saved = incidentRepository.save(incident);
        auditService.record(
                ActorType.ALERTMANAGER,
                "alertmanager",
                "ALERT_REFIRED",
                "INCIDENT",
                saved.getId().toString(),
                saved.getId(),
                Map.of(
                        "reference",
                        saved.getReference(),
                        "escalated",
                        escalated,
                        "severity",
                        saved.getSeverity().name()));
        eventPublisher.publishEvent(
                new IncidentDomainEvent("incident.updated", saved.getId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public IncidentEntity reopenFromAlert(
            IncidentEntity resolvedIncident, Severity incomingSeverity, Instant seenAt) {
        Instant now = clock.instant();
        IncidentStateMachine.validateSystemTransition(
                resolvedIncident.getStatus(), IncidentStatus.OPEN);
        resolvedIncident.setStatus(IncidentStatus.OPEN);
        resolvedIncident.setResolvedAt(null);
        resolvedIncident.setAlertResolvedAt(null);
        resolvedIncident.setResolutionType(null);
        resolvedIncident.setLastSeenAt(seenAt != null ? seenAt : now);
        if (incomingSeverity != null
                && incomingSeverity.isHigherThan(resolvedIncident.getSeverity())) {
            resolvedIncident.setSeverity(incomingSeverity);
        }
        resolvedIncident.setUpdatedAt(now);
        IncidentEntity saved = incidentRepository.save(resolvedIncident);
        auditService.record(
                ActorType.ALERTMANAGER,
                "alertmanager",
                "INCIDENT_REOPENED",
                "INCIDENT",
                saved.getId().toString(),
                saved.getId(),
                Map.of("reference", saved.getReference(), "reason", "alert_reoccurred"));
        metricsService.refreshOpenIncidentGauges();
        eventPublisher.publishEvent(
                new IncidentDomainEvent("incident.updated", saved.getId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public void recordAlertResolved(IncidentEntity incident, Instant resolvedAt) {
        Instant now = clock.instant();
        incident.setAlertResolvedAt(resolvedAt != null ? resolvedAt : now);
        incident.setUpdatedAt(now);
        incidentRepository.save(incident);
        auditService.record(
                ActorType.ALERTMANAGER,
                "alertmanager",
                "ALERT_RESOLVED",
                "INCIDENT",
                incident.getId().toString(),
                incident.getId(),
                Map.of("reference", incident.getReference()));
        eventPublisher.publishEvent(
                new IncidentDomainEvent(
                        "incident.updated", incident.getId(), incident.getReference()));
    }

    @Transactional
    public void autoResolveClearedAlerts(int stabilityMinutes) {
        Instant cutoff = clock.instant().minus(Duration.ofMinutes(stabilityMinutes));
        List<IncidentEntity> candidates =
                incidentRepository
                        .findByAlertResolvedAtIsNotNullAndAlertResolvedAtBeforeAndStatusIn(
                                cutoff,
                                List.of(
                                        IncidentStatus.OPEN,
                                        IncidentStatus.ACKNOWLEDGED,
                                        IncidentStatus.INVESTIGATING));
        for (IncidentEntity inc : candidates) {
            IncidentStateMachine.validateSystemTransition(inc.getStatus(), IncidentStatus.RESOLVED);
            Instant now = clock.instant();
            inc.setStatus(IncidentStatus.RESOLVED);
            inc.setResolvedAt(now);
            inc.setResolutionType(ResolutionType.AUTO_ALERT_CLEARED);
            inc.setResolutionNotes("Alert cleared and remained resolved past stability period.");
            inc.setUpdatedAt(now);
            incidentRepository.save(inc);
            auditService.record(
                    ActorType.SYSTEM,
                    "system",
                    "INCIDENT_AUTO_RESOLVED",
                    "INCIDENT",
                    inc.getId().toString(),
                    inc.getId(),
                    Map.of(
                            "reference",
                            inc.getReference(),
                            "resolutionType",
                            ResolutionType.AUTO_ALERT_CLEARED.name()));
            metricsService.refreshOpenIncidentGauges();
            eventPublisher.publishEvent(
                    new IncidentDomainEvent("incident.updated", inc.getId(), inc.getReference()));
        }
    }

    @Transactional
    public IncidentEntity acknowledge(UUID id, UUID actorId, String actorUsername) {
        IncidentEntity incident = requireIncident(id);
        Instant now = clock.instant();
        if (incident.getStatus() == IncidentStatus.OPEN) {
            IncidentStateMachine.validateManualTransition(
                    incident.getStatus(), IncidentStatus.ACKNOWLEDGED, null, null);
            incident.setStatus(IncidentStatus.ACKNOWLEDGED);
        } else if (incident.getStatus() != IncidentStatus.ACKNOWLEDGED
                && incident.getStatus() != IncidentStatus.INVESTIGATING) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TRANSITION",
                    "Cannot acknowledge incident in status " + incident.getStatus());
        }
        if (incident.getAcknowledgedAt() == null) {
            incident.setAcknowledgedAt(now);
            metricsService.recordTimeToAcknowledge(Duration.between(incident.getDetectedAt(), now));
        }
        if (incident.getAssigneeId() == null) {
            incident.setAssigneeId(actorId);
        }
        incident.setUpdatedAt(now);
        IncidentEntity saved = incidentRepository.save(incident);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "INCIDENT_ACKNOWLEDGED",
                "INCIDENT",
                saved.getId().toString(),
                saved.getId(),
                Map.of("reference", saved.getReference()));
        metricsService.refreshOpenIncidentGauges();
        eventPublisher.publishEvent(
                new IncidentDomainEvent("incident.updated", saved.getId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public IncidentEntity assign(UUID id, UUID assigneeId, String actorUsername) {
        IncidentEntity incident = requireIncident(id);
        String assigneeName = "Unassigned";
        if (assigneeId != null) {
            assigneeName = userService.requireById(assigneeId).getUsername();
        }
        incident.setAssigneeId(assigneeId);
        incident.setUpdatedAt(clock.instant());
        IncidentEntity saved = incidentRepository.save(incident);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "INCIDENT_ASSIGNED",
                "INCIDENT",
                saved.getId().toString(),
                saved.getId(),
                Map.of("reference", saved.getReference(), "assignee", assigneeName));
        eventPublisher.publishEvent(
                new IncidentDomainEvent("incident.updated", saved.getId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public IncidentEntity changePriority(UUID id, Priority priority, String actorUsername) {
        IncidentEntity incident = requireIncident(id);
        Priority oldPriority = incident.getPriority();
        incident.setPriority(priority);
        incident.setUpdatedAt(clock.instant());
        IncidentEntity saved = incidentRepository.save(incident);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "INCIDENT_PRIORITY_CHANGED",
                "INCIDENT",
                saved.getId().toString(),
                saved.getId(),
                Map.of(
                        "reference",
                        saved.getReference(),
                        "from",
                        oldPriority.name(),
                        "to",
                        priority.name()));
        eventPublisher.publishEvent(
                new IncidentDomainEvent("incident.updated", saved.getId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public IncidentEntity transitionManual(
            UUID id,
            IncidentStatus targetStatus,
            String resolutionNotes,
            UUID actorId,
            String actorUsername) {
        IncidentEntity incident = requireIncident(id);
        IncidentStatus from = incident.getStatus();
        IncidentStateMachine.validateManualTransition(
                from, targetStatus, resolutionNotes, incident.getResolutionNotes());
        Instant now = clock.instant();
        incident.setStatus(targetStatus);
        if (targetStatus == IncidentStatus.ACKNOWLEDGED && incident.getAcknowledgedAt() == null) {
            incident.setAcknowledgedAt(now);
            metricsService.recordTimeToAcknowledge(Duration.between(incident.getDetectedAt(), now));
        }
        if (targetStatus == IncidentStatus.OPEN) {
            incident.setResolvedAt(null);
            incident.setClosedAt(null);
            incident.setResolutionType(null);
        } else if (targetStatus == IncidentStatus.CLOSED) {
            if (incident.getResolvedAt() == null) {
                incident.setResolvedAt(now);
            }
            incident.setClosedAt(now);
            if (incident.getResolutionType() == null) {
                incident.setResolutionType(ResolutionType.MANUAL);
            }
            if (resolutionNotes != null && !resolutionNotes.isBlank()) {
                incident.setResolutionNotes(resolutionNotes.trim());
            }
        }
        incident.setUpdatedAt(now);
        IncidentEntity saved = incidentRepository.save(incident);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "INCIDENT_TRANSITIONED",
                "INCIDENT",
                saved.getId().toString(),
                saved.getId(),
                Map.of(
                        "reference",
                        saved.getReference(),
                        "from",
                        from.name(),
                        "to",
                        targetStatus.name()));
        metricsService.refreshOpenIncidentGauges();
        eventPublisher.publishEvent(
                new IncidentDomainEvent("incident.updated", saved.getId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public IncidentEntity transitionSystem(
            UUID id,
            IncidentStatus targetStatus,
            ResolutionType resolutionType,
            String resolutionNotes,
            ActorType actorType,
            String actorId) {
        IncidentEntity incident = requireIncident(id);
        IncidentStatus from = incident.getStatus();
        IncidentStateMachine.validateSystemTransition(from, targetStatus);
        Instant now = clock.instant();
        incident.setStatus(targetStatus);
        if (targetStatus == IncidentStatus.RESOLVED) {
            incident.setResolvedAt(now);
            incident.setResolutionType(resolutionType);
            if (resolutionNotes != null && !resolutionNotes.isBlank()) {
                incident.setResolutionNotes(resolutionNotes);
            }
        }
        incident.setUpdatedAt(now);
        IncidentEntity saved = incidentRepository.save(incident);
        auditService.record(
                actorType,
                actorId,
                "INCIDENT_SYSTEM_TRANSITION",
                "INCIDENT",
                saved.getId().toString(),
                saved.getId(),
                Map.of(
                        "reference",
                        saved.getReference(),
                        "from",
                        from.name(),
                        "to",
                        targetStatus.name()));
        metricsService.refreshOpenIncidentGauges();
        eventPublisher.publishEvent(
                new IncidentDomainEvent("incident.updated", saved.getId(), saved.getReference()));
        return saved;
    }

    @Transactional
    public IncidentCommentEntity addComment(
            UUID incidentId, UUID authorId, String authorUsername, String body) {
        IncidentEntity incident = requireIncident(incidentId);
        Instant now = clock.instant();
        IncidentCommentEntity comment =
                new IncidentCommentEntity(
                        UUID.randomUUID(), incidentId, authorId, body.trim(), now);
        IncidentCommentEntity saved = commentRepository.save(comment);
        incident.setUpdatedAt(now);
        incidentRepository.save(incident);
        auditService.record(
                ActorType.USER,
                authorUsername,
                "INCIDENT_COMMENT_ADDED",
                "INCIDENT",
                incidentId.toString(),
                incidentId,
                Map.of(
                        "reference",
                        incident.getReference(),
                        "commentId",
                        saved.getId().toString()));
        eventPublisher.publishEvent(
                new IncidentDomainEvent("incident.updated", incidentId, incident.getReference()));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<IncidentCommentEntity> listComments(UUID incidentId) {
        requireIncident(incidentId);
        return commentRepository.findByIncidentIdOrderByCreatedAtAsc(incidentId);
    }

    @Transactional
    public IncidentLinkEntity addLink(
            UUID incidentId,
            String linkedType,
            UUID linkedId,
            String linkType,
            String actorUsername) {
        IncidentEntity incident = requireIncident(incidentId);
        if ("INCIDENT".equals(linkedType)) {
            if (incidentId.equals(linkedId)) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "SELF_LINK_NOT_ALLOWED",
                        "Cannot link an incident to itself");
            }
            requireIncident(linkedId);
        }
        Optional<IncidentLinkEntity> existing =
                linkRepository.findByIncidentIdAndLinkedTypeAndLinkedIdAndLinkType(
                        incidentId, linkedType, linkedId, linkType);
        if (existing.isPresent()) {
            return existing.get();
        }
        IncidentLinkEntity saved =
                linkRepository.save(
                        new IncidentLinkEntity(
                                UUID.randomUUID(),
                                incidentId,
                                linkedType,
                                linkedId,
                                linkType,
                                clock.instant()));
        auditService.record(
                ActorType.USER,
                actorUsername,
                "INCIDENT_LINK_ADDED",
                "INCIDENT",
                incidentId.toString(),
                incidentId,
                Map.of(
                        "reference",
                        incident.getReference(),
                        "linkedType",
                        linkedType,
                        "linkedId",
                        linkedId.toString(),
                        "linkType",
                        linkType));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<IncidentLinkEntity> listLinks(UUID incidentId) {
        requireIncident(incidentId);
        return linkRepository.findByIncidentId(incidentId);
    }

    @Transactional(readOnly = true)
    public ImpactSummary getImpact(UUID incidentId) {
        IncidentEntity incident = requireIncident(incidentId);
        List<IncidentLinkEntity> links = linkRepository.findByIncidentId(incidentId);
        List<IncidentEntity> upstreamCauses = new ArrayList<>();
        for (IncidentLinkEntity link : links) {
            if ("CAUSED_BY_UPSTREAM".equals(link.getLinkType())
                    && "INCIDENT".equals(link.getLinkedType())) {
                incidentRepository.findById(link.getLinkedId()).ifPresent(upstreamCauses::add);
            }
        }
        List<UUID> downstreamServiceIds =
                inventoryService.findTransitiveDownstreamIds(incident.getServiceId());
        List<ServiceEntity> downstreamServices =
                downstreamServiceIds.stream().map(inventoryService::requireService).toList();
        List<IncidentEntity> downstreamIncidents =
                downstreamServiceIds.isEmpty()
                        ? List.of()
                        : incidentRepository.findByServiceIdInAndStatusNotIn(
                                downstreamServiceIds, TERMINAL_STATUSES);
        return new ImpactSummary(upstreamCauses, downstreamServices, downstreamIncidents);
    }

    @Transactional(readOnly = true)
    public List<TimelineItem> getTimeline(UUID incidentId) {
        requireIncident(incidentId);
        List<TimelineItem> items = new ArrayList<>();
        for (AuditEventEntity ae :
                auditService.findByIncident(incidentId, PageRequest.of(0, 200)).getContent()) {
            items.add(
                    new TimelineItem(
                            "AUDIT",
                            ae.getOccurredAt(),
                            ae.getActorType().name(),
                            ae.getActorId(),
                            ae.getEventType(),
                            ae.getDetails()));
        }
        for (IncidentCommentEntity c :
                commentRepository.findByIncidentIdOrderByCreatedAtAsc(incidentId)) {
            String author =
                    userService
                            .findByUsername(c.getAuthorId().toString())
                            .map(u -> u.getUsername())
                            .orElseGet(
                                    () -> userService.requireById(c.getAuthorId()).getUsername());
            items.add(
                    new TimelineItem(
                            "COMMENT",
                            c.getCreatedAt(),
                            "USER",
                            author,
                            "COMMENT",
                            Map.of("body", c.getBody(), "commentId", c.getId().toString())));
        }
        items.sort(Comparator.comparing(TimelineItem::occurredAt).reversed());
        return items;
    }

    @Transactional
    public void pauseSlaForServices(List<UUID> serviceIds) {
        if (serviceIds == null || serviceIds.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        for (IncidentEntity inc :
                incidentRepository.findByServiceIdInAndStatusNotIn(serviceIds, TERMINAL_STATUSES)) {
            if (inc.getSlaPausedAt() == null) {
                inc.setSlaPausedAt(now);
                inc.setUpdatedAt(now);
                incidentRepository.save(inc);
            }
        }
    }

    @Transactional
    public void resumeSlaForServices(List<UUID> serviceIds) {
        if (serviceIds == null || serviceIds.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        for (IncidentEntity inc :
                incidentRepository.findByServiceIdInAndStatusNotIn(serviceIds, TERMINAL_STATUSES)) {
            if (inc.getSlaPausedAt() != null) {
                long pausedSec =
                        Math.max(0, Duration.between(inc.getSlaPausedAt(), now).getSeconds());
                inc.setSlaPausedSeconds(inc.getSlaPausedSeconds() + pausedSec);
                if (inc.getAckDueAt() != null) {
                    inc.setAckDueAt(inc.getAckDueAt().plusSeconds(pausedSec));
                }
                if (inc.getResolveDueAt() != null) {
                    inc.setResolveDueAt(inc.getResolveDueAt().plusSeconds(pausedSec));
                }
                inc.setSlaPausedAt(null);
                inc.setUpdatedAt(now);
                incidentRepository.save(inc);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<SlaPolicyEntity> listSlaPolicies() {
        return slaPolicyRepository.findAll();
    }

    @Transactional
    public SlaPolicyEntity updateSlaPolicy(
            Priority priority, int ackMinutes, int resolveMinutes, String actorUsername) {
        SlaPolicyEntity policy =
                slaPolicyRepository
                        .findById(priority)
                        .orElseGet(
                                () ->
                                        new SlaPolicyEntity(
                                                priority,
                                                ackMinutes,
                                                resolveMinutes,
                                                true,
                                                clock.instant()));
        policy.setAckMinutes(ackMinutes);
        policy.setResolveMinutes(resolveMinutes);
        policy.setUpdatedAt(clock.instant());
        SlaPolicyEntity saved = slaPolicyRepository.save(policy);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "SLA_POLICY_UPDATED",
                "SLA_POLICY",
                priority.name(),
                null,
                Map.of("ackMinutes", ackMinutes, "resolveMinutes", resolveMinutes));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<SavedFilterEntity> listSavedFilters(UUID userId) {
        return savedFilterRepository.findVisibleForUser(userId);
    }

    @Transactional
    public SavedFilterEntity createSavedFilter(
            UUID ownerId, String name, Map<String, Object> definition) {
        SavedFilterEntity entity =
                new SavedFilterEntity(
                        UUID.randomUUID(),
                        ownerId,
                        name.trim(),
                        definition,
                        false,
                        clock.instant());
        return savedFilterRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public SlaCalculator.SlaStatus evaluateSla(IncidentEntity incident) {
        return slaCalculator.evaluate(incident, clock.instant());
    }

    private void correlateWithUpstream(IncidentEntity created, Instant now) {
        List<UUID> upstreamServiceIds =
                inventoryService.findTransitiveUpstreamIds(created.getServiceId());
        if (!upstreamServiceIds.isEmpty()) {
            List<IncidentEntity> upstreamIncidents =
                    incidentRepository.findByServiceIdInAndStatusNotIn(
                            upstreamServiceIds, TERMINAL_STATUSES);
            for (IncidentEntity upstream : upstreamIncidents) {
                recordUpstreamCauseLink(created, upstream, now);
            }
        }
        List<UUID> downstreamServiceIds =
                inventoryService.findTransitiveDownstreamIds(created.getServiceId());
        if (!downstreamServiceIds.isEmpty()) {
            Instant windowStart = now.minusSeconds(600);
            List<IncidentEntity> downstreamIncidents =
                    incidentRepository.findByServiceIdInAndStatusNotIn(
                            downstreamServiceIds, TERMINAL_STATUSES);
            for (IncidentEntity downstream : downstreamIncidents) {
                if (downstream.getDetectedAt() != null
                        && !downstream.getDetectedAt().isBefore(windowStart)) {
                    recordUpstreamCauseLink(downstream, created, now);
                }
            }
        }
    }

    private void recordUpstreamCauseLink(
            IncidentEntity downstream, IncidentEntity upstream, Instant now) {
        if (downstream.getId().equals(upstream.getId())) {
            return;
        }
        boolean alreadyLinked =
                linkRepository.findByIncidentId(downstream.getId()).stream()
                        .anyMatch(
                                l ->
                                        "CAUSED_BY_UPSTREAM".equals(l.getLinkType())
                                                && "INCIDENT".equals(l.getLinkedType())
                                                && upstream.getId().equals(l.getLinkedId()));
        if (alreadyLinked) {
            return;
        }
        linkRepository.save(
                new IncidentLinkEntity(
                        UUID.randomUUID(),
                        downstream.getId(),
                        "INCIDENT",
                        upstream.getId(),
                        "CAUSED_BY_UPSTREAM",
                        now));
        auditService.record(
                ActorType.SYSTEM,
                "system",
                "INCIDENT_CORRELATED_UPSTREAM",
                "INCIDENT",
                downstream.getId().toString(),
                downstream.getId(),
                Map.of(
                        "reference",
                        downstream.getReference(),
                        "upstreamReference",
                        upstream.getReference()));
    }

    private SlaPolicyEntity getSlaPolicy(Priority priority) {
        return slaPolicyRepository
                .findById(priority)
                .orElse(new SlaPolicyEntity(priority, 60, 480, true, clock.instant()));
    }

    private String formatReference(long seq) {
        return String.format("INC-%04d", seq);
    }

    public record IncidentFilter(
            UUID customerId,
            UUID serviceId,
            List<IncidentStatus> statuses,
            List<Severity> severities,
            List<Priority> priorities,
            IncidentSource source,
            UUID assigneeId,
            Boolean unassigned,
            Boolean activeOnly,
            Instant detectedAfter,
            Instant detectedBefore,
            String query) {}

    public record ImpactSummary(
            List<IncidentEntity> upstreamCauses,
            List<ServiceEntity> downstreamServices,
            List<IncidentEntity> downstreamIncidents) {}

    public record TimelineItem(
            String kind,
            Instant occurredAt,
            String actorType,
            String actorId,
            String eventType,
            Map<String, Object> details) {}
}
