package com.infracare.contracts;

public enum WorkerTaskStatus {
    REQUESTED,
    APPROVED,
    REJECTED,
    CANCELLED,
    EXPIRED,
    RUNNING,
    EXECUTED,
    EXECUTION_FAILED,
    TIMED_OUT,
    VERIFYING,
    VERIFIED,
    VERIFICATION_FAILED,
    VERIFICATION_UNAVAILABLE;

    public boolean isActiveForServiceLock() {
        return this == REQUESTED
                || this == APPROVED
                || this == RUNNING
                || this == EXECUTED
                || this == VERIFYING;
    }
}
