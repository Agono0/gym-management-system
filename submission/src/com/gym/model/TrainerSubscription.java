package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public class TrainerSubscription implements Billable, Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private int trainerId;
    private String startDate;
    private String endDate;
    private BigDecimal ratePerPeriod;
    private SubscriptionStatus status = SubscriptionStatus.ACTIVE;

    public TrainerSubscription() {
    }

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

    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "TrainerSubscription.customerId");
        this.customerId = customerId;
    }

    public int getTrainerId() {
        return trainerId;
    }

    public void setTrainerId(int trainerId) {
        FieldRules.requirePositive(trainerId, "TrainerSubscription.trainerId");
        this.trainerId = trainerId;
    }

    public String getStartDate() {
        return startDate;
    }

    public void setStartDate(String startDate) {
        FieldRules.requireIsoDate(startDate, "TrainerSubscription.startDate");
        this.startDate = startDate.trim();
    }

    public String getEndDate() {
        return endDate;
    }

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

    public void setRatePerPeriod(BigDecimal ratePerPeriod) {
        FieldRules.requireNonNegative(ratePerPeriod, "TrainerSubscription.ratePerPeriod");
        FieldRules.requireAtMostTwoDecimals(ratePerPeriod, "TrainerSubscription.ratePerPeriod");
        this.ratePerPeriod = ratePerPeriod;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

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

    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (status == null) {
            status = SubscriptionStatus.ACTIVE;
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
