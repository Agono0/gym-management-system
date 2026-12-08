package com.gym.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Represents a customer's monthly subscription with a trainer.
 */
public class TrainerSubscription implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private int trainerId;
    private String startDate;
    private String endDate;
    private BigDecimal ratePerPeriod;
    /**
     * Never null: a new subscription starts as ACTIVE, the default the DAO used to invent
     * at insert time. Owning it here means the object in memory and the row in the
     * database can no longer disagree about the state of an unsaved record.
     */
    private SubscriptionStatus status = SubscriptionStatus.ACTIVE;

    public TrainerSubscription() {
    }

    public TrainerSubscription(int id, int customerId, int trainerId, String startDate,
                               String endDate, BigDecimal ratePerPeriod, SubscriptionStatus status) {
        this.id = id;
        this.customerId = customerId;
        this.trainerId = trainerId;
        this.startDate = startDate;
        this.endDate = endDate;
        this.ratePerPeriod = ratePerPeriod;
        this.status = status == null ? SubscriptionStatus.ACTIVE : status;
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
            throw new IllegalStateException("TrainerSubscription id is already " + this.id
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

    public String getStartDate() {
        return startDate;
    }

    public void setStartDate(String startDate) {
        this.startDate = startDate;
    }

    public String getEndDate() {
        return endDate;
    }

    public void setEndDate(String endDate) {
        this.endDate = endDate;
    }

    public BigDecimal getRatePerPeriod() {
        return ratePerPeriod;
    }

    public void setRatePerPeriod(BigDecimal ratePerPeriod) {
        this.ratePerPeriod = ratePerPeriod;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

    public void setStatus(SubscriptionStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("TrainerSubscription.status cannot be null; a new "
                    + "subscription starts as SubscriptionStatus.ACTIVE");
        }
        this.status = status;
    }

    /**
     * Identity equality: two entities are the same row only once both are saved. An unsaved
     * entity has no key yet, so it equals itself alone - comparing unsaved rows by their
     * shared id 0 made every new TrainerSubscription equal to every other one, and a Set or Map silently
     * collapsed them into a single entry.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TrainerSubscription that = (TrainerSubscription) o;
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
