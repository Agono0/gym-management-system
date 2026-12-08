package com.gym.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Represents a payment transaction made by a customer.
 */
public class Payment implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private Integer membershipId;
    private Integer subscriptionId;
    private Integer sessionId;
    private BigDecimal amount;
    private PaymentMethod method;
    private String date;
    private String receiptNo;
    private boolean voided;
    private String voidReason;
    private String voidedDate;
    private BigDecimal previousAmount;

    public Payment() {
    }

    public Payment(int id, int customerId, Integer membershipId, Integer subscriptionId,
                   Integer sessionId, BigDecimal amount, PaymentMethod method,
                   String date, String receiptNo, boolean voided) {
        this.id = id;
        this.customerId = customerId;
        this.membershipId = membershipId;
        this.subscriptionId = subscriptionId;
        this.sessionId = sessionId;
        this.amount = amount;
        this.method = method;
        this.date = date;
        this.receiptNo = receiptNo;
        this.voided = voided;
    }

    public static Payment forMembership(int customerId, int membershipId, BigDecimal amount,
                                        PaymentMethod method, String date, String receiptNo) {
        Payment payment = new Payment(0, customerId, membershipId, null, null, amount, method, date, receiptNo, false);
        return payment;
    }

    public static Payment forSubscription(int customerId, int subscriptionId, BigDecimal amount,
                                          PaymentMethod method, String date, String receiptNo) {
        Payment payment = new Payment(0, customerId, null, subscriptionId, null, amount, method, date, receiptNo, false);
        return payment;
    }

    public static Payment forSession(int customerId, int sessionId, BigDecimal amount,
                                     PaymentMethod method, String date, String receiptNo) {
        Payment payment = new Payment(0, customerId, null, null, sessionId, amount, method, date, receiptNo, false);
        return payment;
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
            throw new IllegalStateException("Payment id is already " + this.id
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

    public Integer getMembershipId() {
        return membershipId;
    }

    public void setMembershipId(Integer membershipId) {
        this.membershipId = membershipId;
    }

    public Integer getSubscriptionId() {
        return subscriptionId;
    }

    public void setSubscriptionId(Integer subscriptionId) {
        this.subscriptionId = subscriptionId;
    }

    public Integer getSessionId() {
        return sessionId;
    }

    public void setSessionId(Integer sessionId) {
        this.sessionId = sessionId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public void setMethod(PaymentMethod method) {
        this.method = method;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public String getReceiptNo() {
        return receiptNo;
    }

    public void setReceiptNo(String receiptNo) {
        this.receiptNo = receiptNo;
    }

    public boolean isVoided() {
        return voided;
    }

    public void setVoided(boolean voided) {
        this.voided = voided;
    }

    public String getVoidReason() {
        return voidReason;
    }

    public void setVoidReason(String voidReason) {
        this.voidReason = voidReason;
    }

    public String getVoidedDate() {
        return voidedDate;
    }

    public void setVoidedDate(String voidedDate) {
        this.voidedDate = voidedDate;
    }

    public BigDecimal getPreviousAmount() {
        return previousAmount;
    }

    public void setPreviousAmount(BigDecimal previousAmount) {
        this.previousAmount = previousAmount;
    }

    /**
     * Identity equality: two entities are the same row only once both are saved. An unsaved
     * entity has no key yet, so it equals itself alone - comparing unsaved rows by their
     * shared id 0 made every new Payment equal to every other one, and a Set or Map silently
     * collapsed them into a single entry.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Payment payment = (Payment) o;
        return id != 0 && id == payment.id;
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
        return "Payment{" +
                "id=" + id +
                ", customerId=" + customerId +
                ", amount=" + amount +
                ", method=" + method +
                ", date='" + date + '\'' +
                ", receiptNo='" + receiptNo + '\'' +
                ", voided=" + voided +
                '}';
    }
}
