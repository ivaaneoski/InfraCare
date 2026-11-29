package com.infracare.api.audit.web;

import com.infracare.api.audit.persistence.AuditEventEntity;
import com.infracare.contracts.ActorType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEventDto(
        Long id,
        Instant occurredAt,
        ActorType actorType,
        String actorId,
        String eventType,
        String entityType,
        String entityId,
        UUID incidentId,
        String requestId,
        Map<String, Object> details,
        String prevHash,
        String hash) {

    public static AuditEventDto from(AuditEventEntity e) {
        return new AuditEventDto(
                e.getId(),
                e.getOccurredAt(),
                e.getActorType(),
                e.getActorId(),
                e.getEventType(),
                e.getEntityType(),
                e.getEntityId(),
                e.getIncidentId(),
                e.getRequestId(),
                e.getDetails(),
                e.getPrevHash(),
                e.getHash());
    }
}
