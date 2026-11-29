package com.infracare.contracts;

public enum Severity {
    INFO(1, Priority.P4),
    LOW(2, Priority.P4),
    MEDIUM(3, Priority.P3),
    HIGH(4, Priority.P2),
    CRITICAL(5, Priority.P1);

    private final int rank;
    private final Priority defaultPriority;

    Severity(int rank, Priority defaultPriority) {
        this.rank = rank;
        this.defaultPriority = defaultPriority;
    }

    public int rank() {
        return rank;
    }

    public Priority defaultPriority() {
        return defaultPriority;
    }

    public boolean isHigherThan(Severity other) {
        return other == null || this.rank > other.rank;
    }
}
