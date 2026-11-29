package com.infracare.api.alerting.domain;

import com.infracare.api.alerting.persistence.PipelineHeartbeatEntity;
import com.infracare.api.alerting.persistence.PipelineHeartbeatRepository;
import com.infracare.api.maintenance.domain.AlertmanagerClient;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PipelineWatchdogService {

    public static final long DEGRADED_THRESHOLD_SECONDS = 180L;

    private final PipelineHeartbeatRepository heartbeatRepository;
    private final PrometheusClient prometheusClient;
    private final AlertmanagerClient alertmanagerClient;
    private final Clock clock;

    public PipelineWatchdogService(
            PipelineHeartbeatRepository heartbeatRepository,
            PrometheusClient prometheusClient,
            AlertmanagerClient alertmanagerClient,
            MeterRegistry meterRegistry,
            Clock clock) {
        this.heartbeatRepository = heartbeatRepository;
        this.prometheusClient = prometheusClient;
        this.alertmanagerClient = alertmanagerClient;
        this.clock = clock;

        Gauge.builder(
                        "infracare_alert_pipeline_last_heartbeat_age_seconds",
                        this,
                        PipelineWatchdogService::currentHeartbeatAgeSeconds)
                .description("Seconds since the last Watchdog alert heartbeat arrived")
                .register(meterRegistry);
    }

    @Transactional
    public Instant recordHeartbeat() {
        Instant now = clock.instant();
        PipelineHeartbeatEntity entity =
                heartbeatRepository
                        .findById(1)
                        .orElseGet(() -> new PipelineHeartbeatEntity(1, now));
        entity.setLastReceivedAt(now);
        heartbeatRepository.save(entity);
        return now;
    }

    @Transactional(readOnly = true)
    public PipelineStatus getStatus() {
        Optional<Instant> lastHeartbeat =
                heartbeatRepository.findById(1).map(PipelineHeartbeatEntity::getLastReceivedAt);
        long ageSeconds =
                lastHeartbeat
                        .map(t -> Math.max(0L, Duration.between(t, clock.instant()).getSeconds()))
                        .orElse(-1L);
        boolean promUp = prometheusClient.isHealthy();
        boolean amUp = alertmanagerClient.isHealthy();
        boolean heartbeatStale = ageSeconds < 0 || ageSeconds > DEGRADED_THRESHOLD_SECONDS;
        boolean degraded = !promUp || !amUp || heartbeatStale;
        String banner =
                degraded
                        ? "Monitoring pipeline degraded — incident data may be stale"
                        : "Monitoring pipeline healthy";
        return new PipelineStatus(
                !degraded, degraded, promUp, amUp, lastHeartbeat.orElse(null), ageSeconds, banner);
    }

    private double currentHeartbeatAgeSeconds() {
        return heartbeatRepository
                .findById(1)
                .map(
                        h ->
                                (double)
                                        Math.max(
                                                0L,
                                                Duration.between(
                                                                h.getLastReceivedAt(),
                                                                clock.instant())
                                                        .getSeconds()))
                .orElse(-1.0d);
    }

    public record PipelineStatus(
            boolean healthy,
            boolean degraded,
            boolean prometheusUp,
            boolean alertmanagerUp,
            Instant lastHeartbeatAt,
            long heartbeatAgeSeconds,
            String message) {}
}
