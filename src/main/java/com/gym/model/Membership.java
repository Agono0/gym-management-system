package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public class Membership implements Billable, Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private PlanType plan;
    private BigDecimal price;
    private String startDate;
    private String endDate;
    private MembershipStatus status = MembershipStatus.ACTIVE;
    private int frozenDays;

    public Membership() {
    }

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

    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "Membership.customerId");
        this.customerId = customerId;
    }

    public PlanType getPlan() {
        return plan;
    }

    public void setPlan(PlanType plan) {
        if (plan == null) {
            throw new InvalidFieldException("Membership.plan is required");
        }
        this.plan = plan;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        FieldRules.requireNonNegative(price, "Membership.price");
        FieldRules.requireAtMostTwoDecimals(price, "Membership.price");
        this.price = price;
    }

    public String getStartDate() {
        return startDate;
    }

    public void setStartDate(String startDate) {
        FieldRules.requireIsoDate(startDate, "Membership.startDate");
        this.startDate = startDate.trim();
    }

    public String getEndDate() {
        return endDate;
    }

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

    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (status == null) {
            status = MembershipStatus.ACTIVE;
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
