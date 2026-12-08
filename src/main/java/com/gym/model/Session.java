package com.gym.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Represents a personal training session between a customer and a trainer.
 */
public class Session implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private int trainerId;
    private String date;
    private String startTime;
    private int durationMin;
    /**
     * Never null: a new session starts as REQUESTED, the default the DAO used to invent
     * at insert time. Owning it here means the object in memory and the row in the
     * database can no longer disagree about the state of an unsaved record.
     */
    private SessionStatus status = SessionStatus.REQUESTED;
    private Integer availabilityId;
    private Integer subscriptionId;
    private BigDecimal price;
    private String cancelReason;
    private String sessionNotes;

    public Session() {
    }

    public Session(int id, int customerId, int trainerId, String date, String startTime,
                   int durationMin, SessionStatus status, Integer availabilityId,
                   Integer subscriptionId, BigDecimal price, String cancelReason, String sessionNotes) {
        this.id = id;
        this.customerId = customerId;
        this.trainerId = trainerId;
        this.date = date;
        this.startTime = startTime;
        this.durationMin = durationMin;
        this.status = status == null ? SessionStatus.REQUESTED : status;
        this.availabilityId = availabilityId;
        this.subscriptionId = subscriptionId;
        this.price = price;
        this.cancelReason = cancelReason;
        this.sessionNotes = sessionNotes;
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
            throw new IllegalStateException("Session id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public int getCustomerId() {
        return customerId;
    }

    public void setCustomerId(int customerId) {
        this.customerId = customerId;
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

    public int getDurationMin() {
        return durationMin;
    }

    public void setDurationMin(int durationMin) {
        this.durationMin = durationMin;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public void setStatus(SessionStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("Session.status cannot be null; a new "
                    + "session starts as SessionStatus.REQUESTED");
        }
        this.status = status;
    }

    public Integer getAvailabilityId() {
        return availabilityId;
    }

    public void setAvailabilityId(Integer availabilityId) {
        this.availabilityId = availabilityId;
    }

    public Integer getSubscriptionId() {
        return subscriptionId;
    }

    public void setSubscriptionId(Integer subscriptionId) {
        this.subscriptionId = subscriptionId;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }

    public String getSessionNotes() {
        return sessionNotes;
    }

    public void setSessionNotes(String sessionNotes) {
        this.sessionNotes = sessionNotes;
    }

    /**
     * Identity equality: two entities are the same row only once both are saved. An unsaved
     * entity has no key yet, so it equals itself alone - comparing unsaved rows by their
     * shared id 0 made every new Session equal to every other one, and a Set or Map silently
     * collapsed them into a single entry.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Session session = (Session) o;
        return id != 0 && id == session.id;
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
        return "Session{" +
                "id=" + id +
                ", customerId=" + customerId +
                ", trainerId=" + trainerId +
                ", date='" + date + '\'' +
                ", startTime='" + startTime + '\'' +
                ", status=" + status +
                ", price=" + price +
                '}';
    }
}
