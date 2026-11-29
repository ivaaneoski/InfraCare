package com.infracare.api.incident.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.contracts.IncidentSource;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.Priority;
import com.infracare.contracts.Severity;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SlaCalculatorTest {

    private final SlaCalculator calculator = new SlaCalculator();

    @Test
    void classifiesOnTrackAtRiskBreachedPausedAndMet() {
        Instant detected = Instant.parse("2026-11-29T10:00:00Z");
        IncidentEntity inc =
                new IncidentEntity(
                        UUID.randomUUID(),
                        "INC-0001",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "Test",
                        null,
                        Severity.CRITICAL,
                        Priority.P1,
                        IncidentStatus.OPEN,
                        IncidentSource.MANUAL,
                        null,
                        null,
                        "admin",
                        detected,
                        detected.plusSeconds(1000),
                        detected.plusSeconds(10000),
                        Map.of(),
                        detected);

        // 500s remaining out of 1000s = 50% -> ON_TRACK
        SlaCalculator.SlaStatus onTrack = calculator.evaluate(inc, detected.plusSeconds(500));
        assertThat(onTrack.ackState()).isEqualTo(SlaCalculator.SlaState.ON_TRACK);

        // 100s remaining out of 1000s = 10% < 20% -> AT_RISK
        SlaCalculator.SlaStatus atRisk = calculator.evaluate(inc, detected.plusSeconds(900));
        assertThat(atRisk.ackState()).isEqualTo(SlaCalculator.SlaState.AT_RISK);

        // Past due -> BREACHED
        SlaCalculator.SlaStatus breached = calculator.evaluate(inc, detected.plusSeconds(1005));
        assertThat(breached.ackState()).isEqualTo(SlaCalculator.SlaState.BREACHED);

        // Paused -> PAUSED
        inc.setSlaPausedAt(detected.plusSeconds(400));
        SlaCalculator.SlaStatus paused = calculator.evaluate(inc, detected.plusSeconds(2000));
        assertThat(paused.ackState()).isEqualTo(SlaCalculator.SlaState.PAUSED);
        assertThat(paused.ackRemainingSeconds()).isEqualTo(600);
    }
}
