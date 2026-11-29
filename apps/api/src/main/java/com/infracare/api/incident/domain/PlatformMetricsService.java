package com.infracare.api.incident.domain;

import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.incident.persistence.IncidentRepository;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.Severity;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class PlatformMetricsService {

    private final IncidentRepository incidentRepository;
    private final MeterRegistry meterRegistry;
    private final Map<Severity, AtomicLong> openBySeverity = new EnumMap<>(Severity.class);
    private final DistributionSummary ttaSummary;

    public PlatformMetricsService(
            IncidentRepository incidentRepository, MeterRegistry meterRegistry) {
        this.incidentRepository = incidentRepository;
        this.meterRegistry = meterRegistry;
        for (Severity sev : Severity.values()) {
            AtomicLong gaugeVal = new AtomicLong(0);
            openBySeverity.put(sev, gaugeVal);
            Gauge.builder("infracare_incidents_open", gaugeVal, AtomicLong::get)
                    .tag("severity", sev.name())
                    .description("Current count of active incidents by severity")
                    .register(meterRegistry);
        }
        this.ttaSummary =
                DistributionSummary.builder("infracare_time_to_acknowledge_seconds")
                        .description("Time to acknowledge incidents in seconds")
                        .register(meterRegistry);
    }

    @Scheduled(fixedDelay = 15000)
    public void refreshOpenIncidentGauges() {
        List<IncidentEntity> active =
                incidentRepository.findByStatusNotIn(
                        List.of(IncidentStatus.RESOLVED, IncidentStatus.CLOSED));
        Map<Severity, Long> counts = new EnumMap<>(Severity.class);
        for (Severity sev : Severity.values()) {
            counts.put(sev, 0L);
        }
        for (IncidentEntity inc : active) {
            counts.computeIfPresent(inc.getSeverity(), (k, v) -> v + 1);
        }
        for (Severity sev : Severity.values()) {
            openBySeverity.get(sev).set(counts.get(sev));
        }
    }

    public void recordTimeToAcknowledge(Duration duration) {
        if (duration != null && !duration.isNegative()) {
            ttaSummary.record(duration.toSeconds());
        }
    }

    public void recordWebhookReceived(String result) {
        Counter.builder("infracare_webhook_received_total")
                .tag("result", result)
                .register(meterRegistry)
                .increment();
    }

    public Timer.Sample startWebhookTimer() {
        return Timer.start(meterRegistry);
    }

    public void stopWebhookTimer(Timer.Sample sample) {
        sample.stop(
                Timer.builder("infracare_webhook_processing_seconds")
                        .description("Webhook processing duration")
                        .register(meterRegistry));
    }

    public void recordRecoveryOutcome(String actionId, String outcome, Duration duration) {
        Counter.builder("infracare_recovery_tasks_total")
                .tag("action", actionId)
                .tag("outcome", outcome)
                .register(meterRegistry)
                .increment();
        if (duration != null && !duration.isNegative()) {
            Timer.builder("infracare_recovery_duration_seconds")
                    .tag("action", actionId)
                    .register(meterRegistry)
                    .record(duration);
        }
    }
}
