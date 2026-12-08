package com.gym.model;

import java.io.Serializable;
import java.util.Objects;

/**
 * Represents an available time slot on a trainer's schedule.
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
     * Never null: a new slot starts as OPEN, the default the DAO used to invent
     * at insert time. Owning it here means the object in memory and the row in the
     * database can no longer disagree about the state of an unsaved record.
     */
    private AvailabilityStatus status = AvailabilityStatus.OPEN;

    public TrainerAvailability() {
    }

    public TrainerAvailability(int id, int trainerId, String date, String startTime,
                               String endTime, int maxCustomers, AvailabilityStatus status) {
        this.id = id;
        this.trainerId = trainerId;
        this.date = date;
        this.startTime = startTime;
        this.endTime = endTime;
        this.maxCustomers = maxCustomers;
        this.status = status == null ? AvailabilityStatus.OPEN : status;
    }

    public int getId() {
        return id;
    }

    /**
     * Assigns the row identity, once. An insert hands back the key the database generated and
     * the object adopts it here; a different id afterwards would make this object describe a
     * row other than the one that was saved, so the change is refused. An unsaved entity
     * (id 0) still adopts its key exactly as before.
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

    public void setTrainerId(int trainerId) {
        this.trainerId = trainerId;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public String getStartTime() {
        return startTime;
    }

    public void setStartTime(String startTime) {
        this.startTime = startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public void setEndTime(String endTime) {
        this.endTime = endTime;
    }

    public int getMaxCustomers() {
        return maxCustomers;
    }

    public void setMaxCustomers(int maxCustomers) {
        this.maxCustomers = maxCustomers;
    }

    public AvailabilityStatus getStatus() {
        return status;
    }

    public void setStatus(AvailabilityStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("TrainerAvailability.status cannot be null; a new "
                    + "slot starts as AvailabilityStatus.OPEN");
        }
        this.status = status;
    }

    /**
     * Identity equality: two entities are the same row only once both are saved. An unsaved
     * entity has no key yet, so it equals itself alone - comparing unsaved rows by their
     * shared id 0 made every new TrainerAvailability equal to every other one, and a Set or Map silently
     * collapsed them into a single entry.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TrainerAvailability that = (TrainerAvailability) o;
        return id != 0 && id == that.id;
    }

    /**
     * Matches {@link #equals(Object)}: the saved row's id, and the object's own identity while
     * it is still unsaved, so an unsaved entity never hashes like every other unsaved one.
     */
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
