package com.infracare.api.alerting.domain;

import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.api.incident.domain.IncidentService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AlertStabilityScheduler {

    private final IncidentService incidentService;
    private final InfraCareProperties properties;

    public AlertStabilityScheduler(
            IncidentService incidentService, InfraCareProperties properties) {
        this.incidentService = incidentService;
        this.properties = properties;
    }

    @Scheduled(fixedDelay = 15000)
    public void verifyClearedAlerts() {
        int stabilityMinutes =
                properties.incident() != null ? properties.incident().stabilityMinutes() : 2;
        incidentService.autoResolveClearedAlerts(stabilityMinutes);
    }
}
