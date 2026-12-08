package com.gym.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Represents a customer's gym membership plan.
 */
public class Membership implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private PlanType plan;
    private BigDecimal price;
    private String startDate;
    private String endDate;
    /**
     * Never null: a new membership starts as ACTIVE, the default the DAO used to invent
     * at insert time. Owning it here means the object in memory and the row in the
     * database can no longer disagree about the state of an unsaved record.
     */
    private MembershipStatus status = MembershipStatus.ACTIVE;
    private int frozenDays;

    public Membership() {
    }

    public Membership(int id, int customerId, PlanType plan, BigDecimal price,
                      String startDate, String endDate, MembershipStatus status, int frozenDays) {
        this.id = id;
        this.customerId = customerId;
        this.plan = plan;
        this.price = price;
        this.startDate = startDate;
        this.endDate = endDate;
        this.status = status == null ? MembershipStatus.ACTIVE : status;
        this.frozenDays = frozenDays;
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
            throw new IllegalStateException("Membership id is already " + this.id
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

    public PlanType getPlan() {
        return plan;
    }

    public void setPlan(PlanType plan) {
        this.plan = plan;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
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

    public MembershipStatus getStatus() {
        return status;
    }

    public void setStatus(MembershipStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("Membership.status cannot be null; a new "
                    + "membership starts as MembershipStatus.ACTIVE");
        }
        this.status = status;
    }

    public int getFrozenDays() {
        return frozenDays;
    }

    public void setFrozenDays(int frozenDays) {
        this.frozenDays = frozenDays;
    }

    /**
     * Identity equality: two entities are the same row only once both are saved. An unsaved
     * entity has no key yet, so it equals itself alone - comparing unsaved rows by their
     * shared id 0 made every new Membership equal to every other one, and a Set or Map silently
     * collapsed them into a single entry.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Membership that = (Membership) o;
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
