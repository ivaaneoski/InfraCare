package com.infracare.worker;

import com.infracare.contracts.ActorType;
import com.infracare.contracts.AuditHashCalculator;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class WorkerAuditLogger {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public WorkerAuditLogger(JdbcTemplate jdbcTemplate, Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
    }

    @Transactional
    public void record(
            String eventType,
            String entityType,
            String entityId,
            UUID incidentId,
            String correlationId,
            Map<String, Object> details) {
        jdbcTemplate.queryForObject(
                "SELECT pg_advisory_xact_lock(?)",
                Object.class,
                AuditHashCalculator.ADVISORY_LOCK_KEY);

        List<String> prevList =
                jdbcTemplate.query(
                        "SELECT hash FROM audit_event ORDER BY id DESC LIMIT 1",
                        (rs, rn) -> rs.getString("hash"));
        String prevHash =
                prevList.isEmpty() || prevList.get(0) == null
                        ? AuditHashCalculator.GENESIS_HASH
                        : prevList.get(0);

        Instant occurredAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        String canonicalDetails = AuditHashCalculator.canonicalizeFlatMap(details);
        String hash =
                AuditHashCalculator.computeHash(
                        prevHash,
                        occurredAt,
                        ActorType.WORKER,
                        "infracare-worker",
                        eventType,
                        entityType,
                        entityId,
                        incidentId == null ? null : incidentId.toString(),
                        correlationId,
                        canonicalDetails);

        jdbcTemplate.update(
                """
                INSERT INTO audit_event
                    (occurred_at, actor_type, actor_id, event_type, entity_type, entity_id, incident_id, request_id, details, prev_hash, hash)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?)
                """,
                Timestamp.from(occurredAt),
                ActorType.WORKER.name(),
                "infracare-worker",
                eventType,
                entityType,
                entityId,
                incidentId,
                correlationId,
                canonicalDetails,
                prevHash,
                hash);
    }
}
