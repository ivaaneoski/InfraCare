package com.infracare.api.incident.domain;

import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.contracts.IncidentStatus;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Component;

@Component
public class SlaCalculator {

    public enum SlaState {
        ON_TRACK,
        AT_RISK,
        BREACHED,
        PAUSED,
        MET
    }

    public record SlaStatus(
            SlaState ackState,
            long ackRemainingSeconds,
            SlaState resolveState,
            long resolveRemainingSeconds) {}

    public SlaStatus evaluate(IncidentEntity incident, Instant now) {
        if (incident.getSlaPausedAt() != null) {
            long ackRem =
                    incident.getAckDueAt() == null
                            ? 0
                            : Duration.between(incident.getSlaPausedAt(), incident.getAckDueAt())
                                    .getSeconds();
            long resRem =
                    incident.getResolveDueAt() == null
                            ? 0
                            : Duration.between(
                                            incident.getSlaPausedAt(), incident.getResolveDueAt())
                                    .getSeconds();
            return new SlaStatus(SlaState.PAUSED, ackRem, SlaState.PAUSED, resRem);
        }

        SlaState ackState;
        long ackRemaining = 0;
        if (incident.getAcknowledgedAt() != null) {
            ackState =
                    incident.getAckDueAt() != null
                                    && incident.getAcknowledgedAt().isAfter(incident.getAckDueAt())
                            ? SlaState.BREACHED
                            : SlaState.MET;
            if (incident.getAckDueAt() != null) {
                ackRemaining =
                        Duration.between(incident.getAcknowledgedAt(), incident.getAckDueAt())
                                .getSeconds();
            }
        } else if (incident.getAckDueAt() == null) {
            ackState = SlaState.ON_TRACK;
        } else {
            ackRemaining = Duration.between(now, incident.getAckDueAt()).getSeconds();
            long totalAckSeconds =
                    Math.max(
                            1,
                            Duration.between(incident.getDetectedAt(), incident.getAckDueAt())
                                    .getSeconds());
            ackState = classifyRemaining(ackRemaining, totalAckSeconds);
        }

        SlaState resolveState;
        long resolveRemaining = 0;
        boolean finished =
                incident.getStatus() == IncidentStatus.RESOLVED
                        || incident.getStatus() == IncidentStatus.CLOSED;
        Instant doneAt =
                incident.getResolvedAt() != null
                        ? incident.getResolvedAt()
                        : incident.getClosedAt();
        if (finished && doneAt != null) {
            resolveState =
                    incident.getResolveDueAt() != null && doneAt.isAfter(incident.getResolveDueAt())
                            ? SlaState.BREACHED
                            : SlaState.MET;
            if (incident.getResolveDueAt() != null) {
                resolveRemaining =
                        Duration.between(doneAt, incident.getResolveDueAt()).getSeconds();
            }
        } else if (incident.getResolveDueAt() == null) {
            resolveState = SlaState.ON_TRACK;
        } else {
            resolveRemaining = Duration.between(now, incident.getResolveDueAt()).getSeconds();
            long totalResolveSeconds =
                    Math.max(
                            1,
                            Duration.between(incident.getDetectedAt(), incident.getResolveDueAt())
                                    .getSeconds());
            resolveState = classifyRemaining(resolveRemaining, totalResolveSeconds);
        }

        return new SlaStatus(ackState, ackRemaining, resolveState, resolveRemaining);
    }

    private SlaState classifyRemaining(long remainingSeconds, long totalSeconds) {
        if (remainingSeconds < 0) {
            return SlaState.BREACHED;
        }
        if ((double) remainingSeconds / (double) totalSeconds < 0.20d) {
            return SlaState.AT_RISK;
        }
        return SlaState.ON_TRACK;
    }
}
