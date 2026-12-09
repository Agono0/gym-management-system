package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

public class Session implements Billable, Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private int trainerId;
    private String date;
    private String startTime;
    private int durationMin;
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
        FieldRules.requirePositive(customerId, "Session.customerId");
        this.customerId = customerId;
    }

    public int getTrainerId() {
        return trainerId;
    }

    public void setTrainerId(int trainerId) {
        FieldRules.requirePositive(trainerId, "Session.trainerId");
        this.trainerId = trainerId;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        FieldRules.requireIsoDate(date, "Session.date");
        this.date = date.trim();
    }

    public String getStartTime() {
        return startTime;
    }

    public void setStartTime(String startTime) {
        FieldRules.requireIsoTime(startTime, "Session.startTime");
        this.startTime = startTime.trim();
    }

    public int getDurationMin() {
        return durationMin;
    }

    public void setDurationMin(int durationMin) {
        FieldRules.requirePositive(durationMin, "Session.durationMin");
        this.durationMin = durationMin;
    }

    public SessionStatus getStatus() {
        return status;
    }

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

    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (status == null) {
            status = SessionStatus.REQUESTED;
        }
    }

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
