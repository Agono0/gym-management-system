package com.gym.model;

public enum AvailabilityStatus {
    OPEN,
    FULL,
    CLOSED;

    public boolean isDerived() {
        return this == FULL;
    }
}
