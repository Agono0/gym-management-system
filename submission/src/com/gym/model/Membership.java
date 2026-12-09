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
 * Represents a customer's gym membership plan, and is one of the three charges a payment can settle
 * ({@link Billable}).
 *
 * <p>The setters check what a membership can know about itself: the price is money with at most two
 * decimals, the dates are ISO-8601, the end date cannot precede the start, and the status is never
 * null. Rule 7's freeze and renewal arithmetic stays where it is today, in {@code GymRulesHelper}
 * and the screens, because it is a workflow rather than a value the object holds.
 */
public class Membership implements Billable, Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private PlanType plan;
    private BigDecimal price;
    private String startDate;
    private String endDate;
    /**
     * Never null: a new membership starts as ACTIVE, the default the DAO used to invent at insert
     * time.
     */
    private MembershipStatus status = MembershipStatus.ACTIVE;
    private int frozenDays;

    public Membership() {
    }

    /**
     * Builds a membership from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
    public Membership(int id, int customerId, PlanType plan, BigDecimal price,
                      String startDate, String endDate, MembershipStatus status, int frozenDays) {
        setId(id);
        setCustomerId(customerId);
        setPlan(plan);
        setPrice(price);
        setStartDate(startDate);
        setEndDate(endDate);
        setStatus(status == null ? MembershipStatus.ACTIVE : status);
        setFrozenDays(frozenDays);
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
            throw new IllegalStateException("Membership id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public int getCustomerId() {
        return customerId;
    }

    /**
     * Sets the member this plan is sold to. Whether that member exists is a question about other
     * rows, so it stays in {@code MembershipDao}.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "Membership.customerId");
        this.customerId = customerId;
    }

    public PlanType getPlan() {
        return plan;
    }

    /**
     * Sets the plan type.
     *
     * @throws InvalidFieldException when the value is null
     */
    public void setPlan(PlanType plan) {
        if (plan == null) {
            throw new InvalidFieldException("Membership.plan is required");
        }
        this.plan = plan;
    }

    public BigDecimal getPrice() {
        return price;
    }

    /**
     * Sets the price the plan was sold at.
     *
     * @throws InvalidFieldException when the value is missing, negative, or carries more than two
     *     decimal places
     */
    public void setPrice(BigDecimal price) {
        FieldRules.requireNonNegative(price, "Membership.price");
        FieldRules.requireAtMostTwoDecimals(price, "Membership.price");
        this.price = price;
    }

    public String getStartDate() {
        return startDate;
    }

    /**
     * Sets the day the plan starts.
     *
     * @throws InvalidFieldException when the value is missing or not a yyyy-MM-dd date
     */
    public void setStartDate(String startDate) {
        FieldRules.requireIsoDate(startDate, "Membership.startDate");
        this.startDate = startDate.trim();
    }

    public String getEndDate() {
        return endDate;
    }

    /**
     * Sets the day the plan ends, which cannot precede the start date once both are known.
     *
     * @throws InvalidFieldException when the value is missing, not a yyyy-MM-dd date, or earlier
     *     than the start date
     */
    public void setEndDate(String endDate) {
        FieldRules.requireIsoDate(endDate, "Membership.endDate");
        if (startDate != null && !startDate.isEmpty()
                && LocalDate.parse(endDate.trim()).isBefore(LocalDate.parse(startDate))) {
            throw new InvalidFieldException("Membership.endDate (" + endDate.trim()
                    + ") cannot precede Membership.startDate (" + startDate + ")");
        }
        this.endDate = endDate.trim();
    }

    public MembershipStatus getStatus() {
        return status;
    }

    /**
     * Sets the membership state.
     *
     * @throws InvalidFieldException when the value is null
     */
    public void setStatus(MembershipStatus status) {
        if (status == null) {
            throw new InvalidFieldException("Membership.status cannot be null; a new membership "
                    + "starts as " + MembershipStatus.ACTIVE);
        }
        this.status = status;
    }

    public int getFrozenDays() {
        return frozenDays;
    }

    /**
     * Sets how many days the plan has been frozen, which rule 7 adds back to the end date on
     * unfreeze.
     *
     * @throws InvalidFieldException when the value is negative
     */
    public void setFrozenDays(int frozenDays) {
        FieldRules.requireNonNegative(frozenDays, "Membership.frozenDays");
        this.frozenDays = frozenDays;
    }

    @Override
    public int customerId() {
        return customerId;
    }

    @Override
    public BigDecimal amountDue() {
        return price;
    }

    @Override
    public String billingLabel() {
        return "Membership #" + id + " (" + plan + ")";
    }

    @Override
    public void linkInto(Payment payment) {
        payment.setMembershipId(id);
    }

    /**
     * Restores the state default when an older snapshot deserializes with a null status. The DAO
     * used to fall back to ACTIVE at insert time; the model owns that default now, so the model also
     * owns it on the way back in from a {@code .ser} file.
     */
    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (status == null) {
            status = MembershipStatus.ACTIVE;
        }
    }

    /**
     * Identity equality: two entities are the same row only once both are saved, so an unsaved
     * membership never equals every other unsaved one.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Membership that = (Membership) o;
        return id != 0 && id == that.id;
    }

    @Override
    public int hashCode() {
        return id == 0 ? System.identityHashCode(this) : Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Membership{" +
                "id=" + id +
                ", customerId=" + customerId +
                ", plan=" + plan +
                ", price=" + price +
                ", startDate='" + startDate + '\'' +
                ", endDate='" + endDate + '\'' +
                ", status=" + status +
                ", frozenDays=" + frozenDays +
                '}';
    }
}
