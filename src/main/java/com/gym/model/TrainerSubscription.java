package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Represents a customer's paid engagement period with a trainer, and is one of the three charges a
 * payment can settle ({@link Billable}).
 *
 * <p>Rule 11 also says the subscription's trainer has to be the customer's assigned trainer. That
 * check needs the customer row, so it stays in {@code TrainerSubscriptionDao}; the setters cover what
 * the subscription knows on its own.
 */
public class TrainerSubscription implements Billable, Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private int trainerId;
    private String startDate;
    private String endDate;
    private BigDecimal ratePerPeriod;
    /**
     * Never null: a new subscription starts as ACTIVE, the default the DAO used to invent at insert
     * time.
     */
    private SubscriptionStatus status = SubscriptionStatus.ACTIVE;

    public TrainerSubscription() {
    }

    /**
     * Builds a subscription from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
    public TrainerSubscription(int id, int customerId, int trainerId, String startDate,
                               String endDate, BigDecimal ratePerPeriod, SubscriptionStatus status) {
        setId(id);
        setCustomerId(customerId);
        setTrainerId(trainerId);
        setStartDate(startDate);
        setEndDate(endDate);
        setRatePerPeriod(ratePerPeriod);
        setStatus(status == null ? SubscriptionStatus.ACTIVE : status);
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
            throw new IllegalStateException("TrainerSubscription id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public int getCustomerId() {
        return customerId;
    }

    /**
     * Sets the member who pays for the engagement.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "TrainerSubscription.customerId");
        this.customerId = customerId;
    }

    public int getTrainerId() {
        return trainerId;
    }

    /**
     * Sets the coach the engagement is with.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setTrainerId(int trainerId) {
        FieldRules.requirePositive(trainerId, "TrainerSubscription.trainerId");
        this.trainerId = trainerId;
    }

    public String getStartDate() {
        return startDate;
    }

    /**
     * Sets the day the engagement starts.
     *
     * @throws InvalidFieldException when the value is missing or not a yyyy-MM-dd date
     */
    public void setStartDate(String startDate) {
        FieldRules.requireIsoDate(startDate, "TrainerSubscription.startDate");
        this.startDate = startDate.trim();
    }

    public String getEndDate() {
        return endDate;
    }

    /**
     * Sets the day the engagement ends, which cannot precede the start date once both are known.
     *
     * @throws InvalidFieldException when the value is missing, not a yyyy-MM-dd date, or earlier
     *     than the start date
     */
    public void setEndDate(String endDate) {
        FieldRules.requireIsoDate(endDate, "TrainerSubscription.endDate");
        if (startDate != null && !startDate.isEmpty()
                && LocalDate.parse(endDate.trim()).isBefore(LocalDate.parse(startDate))) {
            throw new InvalidFieldException("TrainerSubscription.endDate (" + endDate.trim()
                    + ") cannot precede TrainerSubscription.startDate (" + startDate + ")");
        }
        this.endDate = endDate.trim();
    }

    public BigDecimal getRatePerPeriod() {
        return ratePerPeriod;
    }

    /**
     * Sets the flat rate charged per period.
     *
     * @throws InvalidFieldException when the value is missing, negative, or carries more than two
     *     decimal places
     */
    public void setRatePerPeriod(BigDecimal ratePerPeriod) {
        FieldRules.requireNonNegative(ratePerPeriod, "TrainerSubscription.ratePerPeriod");
        FieldRules.requireAtMostTwoDecimals(ratePerPeriod, "TrainerSubscription.ratePerPeriod");
        this.ratePerPeriod = ratePerPeriod;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

    /**
     * Sets the engagement state.
     *
     * @throws InvalidFieldException when the value is null
     */
    public void setStatus(SubscriptionStatus status) {
        if (status == null) {
            throw new InvalidFieldException("TrainerSubscription.status cannot be null; a new "
                    + "subscription starts as " + SubscriptionStatus.ACTIVE);
        }
        this.status = status;
    }

    @Override
    public int customerId() {
        return customerId;
    }

    @Override
    public BigDecimal amountDue() {
        return ratePerPeriod;
    }

    @Override
    public String billingLabel() {
        return "Trainer subscription #" + id;
    }

    @Override
    public void linkInto(Payment payment) {
        payment.setSubscriptionId(id);
    }

    /**
     * Restores the state default when an older snapshot deserializes with a null status, so a
     * restored subscription cannot reach a DAO without a state.
     */
    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (status == null) {
            status = SubscriptionStatus.ACTIVE;
        }
    }

    /**
     * Identity equality: two entities are the same row only once both are saved, so an unsaved
     * subscription never equals every other unsaved one.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        TrainerSubscription that = (TrainerSubscription) o;
        return id != 0 && id == that.id;
    }

    @Override
    public int hashCode() {
        return id == 0 ? System.identityHashCode(this) : Objects.hash(id);
    }

    @Override
    public String toString() {
        return "TrainerSubscription{" +
                "id=" + id +
                ", customerId=" + customerId +
                ", trainerId=" + trainerId +
                ", startDate='" + startDate + '\'' +
                ", endDate='" + endDate + '\'' +
                ", ratePerPeriod=" + ratePerPeriod +
                ", status=" + status +
                '}';
    }
}
