package com.gym.model;

/**
 * Lifecycle state of a personal training session (rule 18).
 *
 * <p>The enum owns the booking lifecycle: {@link #canTransitionTo(SessionStatus)} answers
 * whether one status may become another, so the booking rules live with the values they
 * describe instead of being restated wherever a session is confirmed, completed, marked
 * no-show or cancelled.</p>
 */
public enum SessionStatus {
    /** A customer asked for the slot; nothing is reserved yet. */
    REQUESTED,
    /** A trainer or admin accepted the request; the slot is reserved. */
    CONFIRMED,
    /** The session happened. */
    COMPLETED,
    /** The customer did not turn up to a confirmed session. */
    NO_SHOW,
    /** The session was called off before it happened. */
    CANCELLED;

    /**
     * Whether a session in this status may move to {@code target}.
     *
     * <p>Only forward moves out of a live booking are allowed:</p>
     * <ul>
     *   <li>{@code REQUESTED} to {@code CONFIRMED} or {@code CANCELLED}</li>
     *   <li>{@code CONFIRMED} to {@code COMPLETED}, {@code NO_SHOW} or {@code CANCELLED}</li>
     * </ul>
     *
     * <p>{@code COMPLETED}, {@code NO_SHOW} and {@code CANCELLED} are final, and nothing may
     * go back to {@code REQUESTED}. Staying in the same status is not a transition, so this
     * answers {@code true} for it; callers only ask about actual changes.</p>
     *
     * @param target the status the session would move to
     * @return true when the move is allowed
     */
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
