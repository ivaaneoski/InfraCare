package com.infracare.api.common.domain;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "infracare")
public record InfraCareProperties(
        boolean labMode,
        String labToken,
        String publicBaseUrl,
        String cataloguePath,
        String runbooksDir,
        String smtpFrom,
        WebhookProperties webhook,
        SeedProperties seed,
        RecoveryProperties recovery,
        IncidentProperties incident,
        ProbeProperties probe,
        ClientUrlProperties prometheus,
        ClientUrlProperties alertmanager) {

    public record WebhookProperties(String username, String password) {}

    public record SeedProperties(
            String adminPassword,
            String leadPassword,
            String engineerPassword,
            String viewerPassword) {}

    public record RecoveryProperties(
            boolean requireSeparateApprover,
            int approvalExpiryMinutes,
            int verifyMaxAttempts,
            int verifyIntervalSeconds) {}

    public record IncidentProperties(int reopenWindowMinutes, int stabilityMinutes) {}

    public record ProbeProperties(List<String> allowedHosts) {
        public ProbeProperties {
            allowedHosts = allowedHosts == null ? List.of() : List.copyOf(allowedHosts);
        }
    }

    public record ClientUrlProperties(String baseUrl) {}
}
