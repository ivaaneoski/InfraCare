package com.infracare.api.incident.domain;

import com.infracare.api.common.domain.DomainException;
import com.infracare.contracts.IncidentStatus;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;

public final class IncidentStateMachine {

    private static final Map<IncidentStatus, Set<IncidentStatus>> MANUAL_TRANSITIONS =
            new EnumMap<>(IncidentStatus.class);
    private static final Map<IncidentStatus, Set<IncidentStatus>> SYSTEM_TRANSITIONS =
            new EnumMap<>(IncidentStatus.class);

    static {
        MANUAL_TRANSITIONS.put(
                IncidentStatus.OPEN,
                EnumSet.of(
                        IncidentStatus.ACKNOWLEDGED,
                        IncidentStatus.INVESTIGATING,
                        IncidentStatus.CLOSED));
        MANUAL_TRANSITIONS.put(
                IncidentStatus.ACKNOWLEDGED,
                EnumSet.of(IncidentStatus.INVESTIGATING, IncidentStatus.CLOSED));
        MANUAL_TRANSITIONS.put(
                IncidentStatus.INVESTIGATING,
                EnumSet.of(IncidentStatus.ACKNOWLEDGED, IncidentStatus.CLOSED));
        MANUAL_TRANSITIONS.put(
                IncidentStatus.AWAITING_APPROVAL, EnumSet.noneOf(IncidentStatus.class));
        MANUAL_TRANSITIONS.put(IncidentStatus.RECOVERING, EnumSet.noneOf(IncidentStatus.class));
        MANUAL_TRANSITIONS.put(
                IncidentStatus.RESOLVED, EnumSet.of(IncidentStatus.OPEN, IncidentStatus.CLOSED));
        MANUAL_TRANSITIONS.put(IncidentStatus.CLOSED, EnumSet.noneOf(IncidentStatus.class));

        SYSTEM_TRANSITIONS.put(IncidentStatus.OPEN, EnumSet.of(IncidentStatus.RESOLVED));
        SYSTEM_TRANSITIONS.put(
                IncidentStatus.ACKNOWLEDGED,
                EnumSet.of(IncidentStatus.AWAITING_APPROVAL, IncidentStatus.RESOLVED));
        SYSTEM_TRANSITIONS.put(
                IncidentStatus.INVESTIGATING,
                EnumSet.of(IncidentStatus.AWAITING_APPROVAL, IncidentStatus.RESOLVED));
        SYSTEM_TRANSITIONS.put(
                IncidentStatus.AWAITING_APPROVAL,
                EnumSet.of(IncidentStatus.INVESTIGATING, IncidentStatus.RECOVERING));
        SYSTEM_TRANSITIONS.put(
                IncidentStatus.RECOVERING,
                EnumSet.of(IncidentStatus.RESOLVED, IncidentStatus.INVESTIGATING));
        SYSTEM_TRANSITIONS.put(IncidentStatus.RESOLVED, EnumSet.of(IncidentStatus.OPEN));
        SYSTEM_TRANSITIONS.put(IncidentStatus.CLOSED, EnumSet.noneOf(IncidentStatus.class));
    }

    private IncidentStateMachine() {}

    public static void validateManualTransition(
            IncidentStatus from, IncidentStatus to, String resolutionNotes, String existingNotes) {
        if (from == to) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TRANSITION",
                    "Incident is already in status " + to);
        }
        Set<IncidentStatus> allowed = MANUAL_TRANSITIONS.getOrDefault(from, Set.of());
        if (!allowed.contains(to)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TRANSITION",
                    "Manual transition from " + from + " to " + to + " is not permitted");
        }
        if (to == IncidentStatus.CLOSED) {
            boolean hasNote =
                    (resolutionNotes != null && !resolutionNotes.isBlank())
                            || (from == IncidentStatus.RESOLVED
                                    && existingNotes != null
                                    && !existingNotes.isBlank());
            if (!hasNote) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "RESOLUTION_NOTE_REQUIRED",
                        "Closing an incident requires a resolution note.");
            }
        }
    }

    public static void validateSystemTransition(IncidentStatus from, IncidentStatus to) {
        Set<IncidentStatus> allowed = SYSTEM_TRANSITIONS.getOrDefault(from, Set.of());
        if (!allowed.contains(to)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INVALID_TRANSITION",
                    "System transition from " + from + " to " + to + " is not permitted");
        }
    }
}
