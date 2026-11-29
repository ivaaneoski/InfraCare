package com.infracare.contracts;

public enum IncidentStatus {
    OPEN,
    ACKNOWLEDGED,
    INVESTIGATING,
    AWAITING_APPROVAL,
    RECOVERING,
    RESOLVED,
    CLOSED;

    public boolean isTerminalOrClosed() {
        return this == RESOLVED || this == CLOSED;
    }
}
