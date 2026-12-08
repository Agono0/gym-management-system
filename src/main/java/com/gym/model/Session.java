package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Represents a personal training session between a customer and a trainer, and is one of the three
 * charges a payment can settle ({@link Billable}).
 *
 * <p>Rule 11 has two halves. The price half is local to the session, so the setters enforce it: a
 * session covered by a subscription must be priced zero, checked from both sides so neither order of
 * assignment can slip past it. The trainer half needs the subscription and the customer rows, so it
 * stays in {@code SessionDao}. Rule 18's legal transitions are a question about a change of state, so
 * they live on {@link SessionStatus#canTransitionTo(SessionStatus)} and {@code SessionDao} asks the
 * enum instead of keeping its own copy.
 */
public class Session implements Billable, Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private int trainerId;
    private String date;
    private String startTime;
    private int durationMin;
    /**
     * Never null: a new session starts as REQUESTED, the default the DAO used to invent at insert
     * time.
     */
    private SessionStatus status = SessionStatus.REQUESTED;
    private Integer availabilityId;
    private Integer subscriptionId;
    private BigDecimal price;
    private String cancelReason;
    private String sessionNotes;

    public Session() {
    }

    /**
     * Builds a session from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
    public Session(int id, int customerId, int trainerId, String date, String startTime,
                   int durationMin, SessionStatus status, Integer availabilityId,
                   Integer subscriptionId, BigDecimal price, String cancelReason, String sessionNotes) {
        setId(id);
        setCustomerId(customerId);
        setTrainerId(trainerId);
        setDate(date);
        setStartTime(startTime);
        setDurationMin(durationMin);
        setStatus(status == null ? SessionStatus.REQUESTED : status);
        setAvailabilityId(availabilityId);
        setSubscriptionId(subscriptionId);
        setPrice(price);
        setCancelReason(cancelReason);
        setSessionNotes(sessionNotes);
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
            throw new IllegalStateException("Session id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public int getCustomerId() {
        return customerId;
    }

    /**
     * Sets the member the session is booked for.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "Session.customerId");
        this.customerId = customerId;
    }

    public int getTrainerId() {
        return trainerId;
    }

    /**
     * Sets the coach who takes the session.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setTrainerId(int trainerId) {
        FieldRules.requirePositive(trainerId, "Session.trainerId");
        this.trainerId = trainerId;
    }

    public String getDate() {
        return date;
    }

    /**
     * Sets the day of the session.
     *
     * @throws InvalidFieldException when the value is missing or not a yyyy-MM-dd date
     */
    public void setDate(String date) {
        FieldRules.requireIsoDate(date, "Session.date");
        this.date = date.trim();
    }

    public String getStartTime() {
        return startTime;
    }

    /**
     * Sets the start time of the session.
     *
     * @throws InvalidFieldException when the value is missing or not an HH:mm time
     */
    public void setStartTime(String startTime) {
        FieldRules.requireIsoTime(startTime, "Session.startTime");
        this.startTime = startTime.trim();
    }

    public int getDurationMin() {
        return durationMin;
    }

    /**
     * Sets how long the session runs, in minutes.
     *
     * @throws InvalidFieldException when the value is zero or negative
     */
    public void setDurationMin(int durationMin) {
        FieldRules.requirePositive(durationMin, "Session.durationMin");
        this.durationMin = durationMin;
    }

    public SessionStatus getStatus() {
        return status;
    }

    /**
     * Sets the session state. Whether a change is legal is rule 18's business and belongs to
     * {@link SessionStatus#canTransitionTo(SessionStatus)}; the setter only refuses a missing state.
     *
     * @throws InvalidFieldException when the value is null
     */
    public void setStatus(SessionStatus status) {
        if (status == null) {
            throw new InvalidFieldException("Session.status cannot be null; a new session starts as "
                    + SessionStatus.REQUESTED);
        }
        this.status = status;
    }

    public Integer getAvailabilityId() {
        return availabilityId;
    }

    /**
     * Sets the published slot the session is fitted into, when it has one.
     *
     * @throws InvalidFieldException when the value is present but not a positive id
     */
    public void setAvailabilityId(Integer availabilityId) {
        if (availabilityId != null && availabilityId.intValue() <= 0) {
            throw new InvalidFieldException("Session.availabilityId must be a positive id when it is "
                    + "set (got: " + availabilityId + ")");
        }
        this.availabilityId = availabilityId;
    }

    public Integer getSubscriptionId() {
        return subscriptionId;
    }

    /**
     * Sets the subscription that covers this session. Rule 11: a covered session is priced zero, so
     * attaching a subscription to a session that already carries a price is refused.
     *
     * @throws InvalidFieldException when the id is present but not positive, or when the session
     *     already carries a non-zero price
     */
    public void setSubscriptionId(Integer subscriptionId) {
        if (subscriptionId != null && subscriptionId.intValue() <= 0) {
            throw new InvalidFieldException("Session.subscriptionId must be a positive id when it is "
                    + "set (got: " + subscriptionId + ")");
        }
        if (subscriptionId != null && price != null && price.compareTo(BigDecimal.ZERO) != 0) {
            throw new InvalidFieldException("Rule 11: Session #" + id + " is priced "
                    + price.toPlainString() + " and cannot be covered by subscription #"
                    + subscriptionId + "; a covered session is priced 0");
        }
        this.subscriptionId = subscriptionId;
    }

    public BigDecimal getPrice() {
        return price;
    }

    /**
     * Sets the ad-hoc price of the session. Rule 11: a session covered by a subscription must be
     * priced zero, so a non-zero price on a covered session is refused here as well.
     *
     * @throws InvalidFieldException when the value is negative, carries more than two decimal
     *     places, or is non-zero while a subscription covers the session
     */
    public void setPrice(BigDecimal price) {
        if (price != null) {
            FieldRules.requireNonNegative(price, "Session.price");
            FieldRules.requireAtMostTwoDecimals(price, "Session.price");
            if (subscriptionId != null && price.compareTo(BigDecimal.ZERO) != 0) {
                throw new InvalidFieldException("Rule 11: Session #" + id + " is covered by "
                        + "subscription #" + subscriptionId + ", so its price must be 0 (got: "
                        + price.toPlainString() + ")");
            }
        }
        this.price = price;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    /**
     * Sets why the session was cancelled. Rule 10 records the reason with the cancellation; the
     * workflow that cancels a session supplies it, so the setter keeps the text as given.
     */
    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }

    public String getSessionNotes() {
        return sessionNotes;
    }

    public void setSessionNotes(String sessionNotes) {
        this.sessionNotes = sessionNotes;
    }

    @Override
    public int customerId() {
        return customerId;
    }

    @Override
    public BigDecimal amountDue() {
        return price == null ? BigDecimal.ZERO : price;
    }

    @Override
    public String billingLabel() {
        return "Session #" + id;
    }

    @Override
    public void linkInto(Payment payment) {
        payment.setSessionId(id);
    }

    /**
     * Restores the state default when an older snapshot deserializes with a null status, so a
     * restored session cannot reach a DAO without a state.
     */
    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (status == null) {
            status = SessionStatus.REQUESTED;
        }
    }

    /**
     * Identity equality: two entities are the same row only once both are saved, so an unsaved
     * session never equals every other unsaved one.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Session session = (Session) o;
        return id != 0 && id == session.id;
    }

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
