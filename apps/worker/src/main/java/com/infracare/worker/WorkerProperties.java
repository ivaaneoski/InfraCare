package com.infracare.worker;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "infracare")
public record WorkerProperties(
        boolean labMode,
        String cataloguePath,
        String dockerHost,
        RecoveryProperties recovery,
        WorkerNodeProperties worker) {

    public record RecoveryProperties(boolean requireSeparateApprover) {}

    public record WorkerNodeProperties(long pollIntervalMs, String instanceId) {}
}
