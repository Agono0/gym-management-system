package com.gym.model;

public enum SessionStatus {
    REQUESTED,
    CONFIRMED,
    COMPLETED,
    NO_SHOW,
    CANCELLED;

    public boolean canTransitionTo(SessionStatus target) {
        if (target == null || target == this) {
            return target == this;
        }
        switch (this) {
            case REQUESTED:
                return target == CONFIRMED || target == CANCELLED;
            case CONFIRMED:
                return target == COMPLETED || target == NO_SHOW || target == CANCELLED;
            default:
                return false;
        }
    }
}
