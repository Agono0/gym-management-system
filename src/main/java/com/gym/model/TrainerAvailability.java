package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Represents an available time slot on a trainer's schedule.
 *
 * <p>Rule 8 says a slot's start has to precede its end and its cap has to be a real number; both are
 * local to the slot, so the setters enforce them. Rule 13 says {@code FULL} is derived from
 * occupancy and never set by hand, so {@link #setStatus(AvailabilityStatus)} refuses it and
 * {@link #isFull(int)} answers the occupancy question. Overlap with another slot of the same coach
 * needs other rows and stays in {@code TrainerAvailabilityDao}.
 */
public class TrainerAvailability implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int trainerId;
    private String date;
    private String startTime;
    private String endTime;
    private int maxCustomers;
    /**
     * Never null: a new slot starts as OPEN, the default the DAO used to invent at insert time.
     */
    private AvailabilityStatus status = AvailabilityStatus.OPEN;

    public TrainerAvailability() {
    }

    /**
     * Builds a slot from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
    public TrainerAvailability(int id, int trainerId, String date, String startTime,
                               String endTime, int maxCustomers, AvailabilityStatus status) {
        setId(id);
        setTrainerId(trainerId);
        setDate(date);
        setStartTime(startTime);
        setEndTime(endTime);
        setMaxCustomers(maxCustomers);
        setStatus(status == null ? AvailabilityStatus.OPEN : status);
    }

    public int getId() {
        return id;
    }

    /**
     * Assigns the row identity, once. An insert hands back the key the database generated and the
     * object adopts it here; a different id afterwards would make this object describe a row other
     * than the one that was saved, so the change is refused.
     *
     * @throws IllegalStateException when the entity already carries a different saved id
     */
    public void setId(int id) {
        if (this.id == id) {
            return;
        }
        if (this.id != 0) {
            throw new IllegalStateException("TrainerAvailability id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public int getTrainerId() {
        return trainerId;
    }

    /**
     * Sets the coach who publishes the slot.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setTrainerId(int trainerId) {
        FieldRules.requirePositive(trainerId, "TrainerAvailability.trainerId");
        this.trainerId = trainerId;
    }

    public String getDate() {
        return date;
    }

    /**
     * Sets the day of the slot.
     *
     * @throws InvalidFieldException when the value is missing or not a yyyy-MM-dd date
     */
    public void setDate(String date) {
        FieldRules.requireIsoDate(date, "TrainerAvailability.date");
        this.date = date.trim();
    }

    public String getStartTime() {
        return startTime;
    }

    /**
     * Sets when the slot opens.
     *
     * @throws InvalidFieldException when the value is missing or not an HH:mm time
     */
    public void setStartTime(String startTime) {
        FieldRules.requireIsoTime(startTime, "TrainerAvailability.startTime");
        this.startTime = startTime.trim();
    }

    public String getEndTime() {
        return endTime;
    }

    /**
     * Sets when the slot closes, which rule 8 requires to be after the start once both are known.
     *
     * @throws InvalidFieldException when the value is missing, not an HH:mm time, or not after the
     *     start time
     */
    public void setEndTime(String endTime) {
        FieldRules.requireIsoTime(endTime, "TrainerAvailability.endTime");
        if (startTime != null && !startTime.isEmpty()
                && !LocalTime.parse(startTime).isBefore(LocalTime.parse(endTime.trim()))) {
            throw new InvalidFieldException("Rule 8: TrainerAvailability.startTime (" + startTime
                    + ") must precede endTime (" + endTime.trim() + ")");
        }
        this.endTime = endTime.trim();
    }

    public int getMaxCustomers() {
        return maxCustomers;
    }

    /**
     * Sets the cap per slot.
     *
     * @throws InvalidFieldException when the value is zero or negative
     */
    public void setMaxCustomers(int maxCustomers) {
        FieldRules.requirePositive(maxCustomers, "TrainerAvailability.maxCustomers");
        this.maxCustomers = maxCustomers;
    }

    public AvailabilityStatus getStatus() {
        return status;
    }

    /**
     * Sets the slot state. Rule 13: {@code FULL} is derived from how many confirmed sessions the slot
     * holds, so it cannot be set by hand; only {@code OPEN} and {@code CLOSED} are.
     *
     * @throws InvalidFieldException when the value is null or {@code FULL}
     */
    public void setStatus(AvailabilityStatus status) {
        if (status == null) {
            throw new InvalidFieldException("TrainerAvailability.status cannot be null; a new slot "
                    + "starts as " + AvailabilityStatus.OPEN);
        }
        if (status.isDerived()) {
            throw new InvalidFieldException("Rule 13: " + status + " is derived from occupancy and "
                    + "cannot be set by hand; use " + AvailabilityStatus.OPEN + " or "
                    + AvailabilityStatus.CLOSED);
        }
        this.status = status;
    }

    /**
     * Rule 13 and rule 17: a slot is full when the confirmed sessions in it reach the cap. Counting
     * those sessions needs the database, so the caller passes the count in; this method owns the
     * comparison, which is the part that used to be copied into {@code GymRulesHelper}.
     *
     * @param confirmedSessions how many CONFIRMED sessions the slot currently holds
     * @return true when the slot has reached its cap
     */
    public boolean isFull(int confirmedSessions) {
        return confirmedSessions >= maxCustomers;
    }

    /**
     * Restores the state default when an older snapshot deserializes with a null status, so a
     * restored slot cannot reach a DAO without a state.
     */
    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (status == null) {
            status = AvailabilityStatus.OPEN;
        }
    }

    /**
     * Identity equality: two entities are the same row only once both are saved, so an unsaved slot
     * never equals every other unsaved one.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        TrainerAvailability that = (TrainerAvailability) o;
        return id != 0 && id == that.id;
    }

    @Override
    public int hashCode() {
        return id == 0 ? System.identityHashCode(this) : Objects.hash(id);
    }

    @Override
    public String toString() {
        return "TrainerAvailability{" +
                "id=" + id +
                ", trainerId=" + trainerId +
                ", date='" + date + '\'' +
                ", startTime='" + startTime + '\'' +
                ", endTime='" + endTime + '\'' +
                ", maxCustomers=" + maxCustomers +
                ", status=" + status +
                '}';
    }
}
