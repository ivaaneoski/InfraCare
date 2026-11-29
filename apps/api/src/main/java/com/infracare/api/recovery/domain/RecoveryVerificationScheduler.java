package com.infracare.api.recovery.domain;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RecoveryVerificationScheduler {

    private final RecoveryService recoveryService;

    public RecoveryVerificationScheduler(RecoveryService recoveryService) {
        this.recoveryService = recoveryService;
    }

    @Scheduled(fixedDelay = 3000)
    public void poll() {
        recoveryService.processPendingVerificationsAndFailures();
    }
}
