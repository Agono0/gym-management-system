package com.gym.model;

/**
 * Status of a trainer availability time slot (rule 13).
 *
 * <p>{@link #OPEN} and {@link #CLOSED} are what the trainer stores. {@link #FULL} is derived
 * from the bookings against the slot's capacity, so it is never written to the database and
 * {@link TrainerAvailability} refuses to be set to it.</p>
 */
public enum AvailabilityStatus {
    /** The slot can take more bookings. */
    OPEN,
    /** The slot is at capacity; derived from bookings, not stored. */
    FULL,
    /** The trainer is not offering this slot at all. */
    CLOSED;

    /**
     * Whether this status is worked out from other data rather than stored on the slot.
     *
     * @return true for {@link #FULL} only
     */
    public boolean isDerived() {
        return this == FULL;
    }
}
