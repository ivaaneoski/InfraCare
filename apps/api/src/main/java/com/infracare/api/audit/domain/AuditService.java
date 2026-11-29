package com.infracare.api.audit.domain;

import com.infracare.api.audit.persistence.AuditEventEntity;
import com.infracare.api.audit.persistence.AuditEventRepository;
import com.infracare.api.common.domain.CorrelationContext;
import com.infracare.contracts.ActorType;
import com.infracare.contracts.AuditHashCalculator;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditEventRepository repository;
    private final Clock clock;

    public AuditService(AuditEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public AuditEventEntity record(
            ActorType actorType,
            String actorId,
            String eventType,
            String entityType,
            String entityId,
            UUID incidentId,
            Map<String, Object> details) {
        repository.acquireChainLock(AuditHashCalculator.ADVISORY_LOCK_KEY);
        String prevHash =
                repository
                        .findTopByOrderByIdDesc()
                        .map(AuditEventEntity::getHash)
                        .orElse(AuditHashCalculator.GENESIS_HASH);

        Instant occurredAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        String requestId = MDC.get(CorrelationContext.MDC_KEY);
        Map<String, Object> safeDetails = sanitizeDetails(details);
        String canonicalDetails = AuditHashCalculator.canonicalizeFlatMap(safeDetails);
        String hash =
                AuditHashCalculator.computeHash(
                        prevHash,
                        occurredAt,
                        actorType,
                        actorId,
                        eventType,
                        entityType,
                        entityId,
                        incidentId == null ? null : incidentId.toString(),
                        requestId,
                        canonicalDetails);

        AuditEventEntity entity =
                new AuditEventEntity(
                        occurredAt,
                        actorType,
                        actorId,
                        eventType,
                        entityType,
                        entityId,
                        incidentId,
                        requestId,
                        safeDetails,
                        prevHash,
                        hash);
        return repository.save(entity);
    }

    @Transactional(readOnly = true)
    public Page<AuditEventEntity> search(
            String eventType, String entityType, UUID incidentId, Pageable pageable) {
        Specification<AuditEventEntity> spec =
                (root, query, cb) -> {
                    List<Predicate> predicates = new ArrayList<>();
                    if (eventType != null && !eventType.isBlank()) {
                        predicates.add(cb.equal(root.get("eventType"), eventType.trim()));
                    }
                    if (entityType != null && !entityType.isBlank()) {
                        predicates.add(cb.equal(root.get("entityType"), entityType.trim()));
                    }
                    if (incidentId != null) {
                        predicates.add(cb.equal(root.get("incidentId"), incidentId));
                    }
                    return cb.and(predicates.toArray(Predicate[]::new));
                };
        return repository.findAll(spec, pageable);
    }

    @Transactional(readOnly = true)
    public Page<AuditEventEntity> findByIncident(UUID incidentId, Pageable pageable) {
        return repository.findByIncidentIdOrderByOccurredAtDescIdDesc(incidentId, pageable);
    }

    @Transactional(readOnly = true)
    public AuditVerificationResult verifyChain() {
        List<AuditEventEntity> events = repository.findAllByOrderByIdAsc();
        String expectedPrev = AuditHashCalculator.GENESIS_HASH;
        for (AuditEventEntity event : events) {
            if (!expectedPrev.equals(event.getPrevHash())) {
                return new AuditVerificationResult(
                        false,
                        events.size(),
                        event.getId(),
                        "Previous hash mismatch at event id " + event.getId());
            }
            String canonical = AuditHashCalculator.canonicalizeFlatMap(event.getDetails());
            String recomputed =
                    AuditHashCalculator.computeHash(
                            event.getPrevHash(),
                            event.getOccurredAt().truncatedTo(ChronoUnit.MICROS),
                            event.getActorType(),
                            event.getActorId(),
                            event.getEventType(),
                            event.getEntityType(),
                            event.getEntityId(),
                            event.getIncidentId() == null ? null : event.getIncidentId().toString(),
                            event.getRequestId(),
                            canonical);
            if (!recomputed.equals(event.getHash())) {
                return new AuditVerificationResult(
                        false,
                        events.size(),
                        event.getId(),
                        "Hash mismatch at event id " + event.getId());
            }
            expectedPrev = event.getHash();
        }
        return new AuditVerificationResult(
                true, events.size(), null, "All " + events.size() + " audit events verified.");
    }

    private Map<String, Object> sanitizeDetails(Map<String, Object> details) {
        if (details == null || details.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> safe = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : details.entrySet()) {
            String key = entry.getKey();
            if (key == null) {
                continue;
            }
            String lower = key.toLowerCase();
            if (lower.contains("password")
                    || lower.contains("secret")
                    || lower.contains("token")
                    || lower.contains("authorization")) {
                safe.put(key, "[REDACTED]");
            } else {
                safe.put(key, entry.getValue());
            }
        }
        return safe;
    }

    public record AuditVerificationResult(
            boolean valid, long totalEvents, Long firstMismatchId, String message) {}
}
