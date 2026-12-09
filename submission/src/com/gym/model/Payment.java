package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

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
        setId(id);
        setCustomerId(customerId);
        setMembershipId(membershipId);
        setSubscriptionId(subscriptionId);
        setSessionId(sessionId);
        setAmount(amount);
        setMethod(method);
        setDate(date);
        setReceiptNo(receiptNo);
        setVoided(voided);
    }

    public static Payment forBillable(Billable target, PaymentMethod method, String date,
                                      String receiptNo) {
        Payment payment = new Payment();
        payment.setCustomerId(target.customerId());
        payment.setAmount(target.amountDue());
        payment.setMethod(method);
        payment.setDate(date);
        payment.setReceiptNo(receiptNo);
        target.linkInto(payment);
        return payment;
    }

    public static Payment forMembership(int customerId, int membershipId, BigDecimal amount,
                                        PaymentMethod method, String date, String receiptNo) {
        return new Payment(0, customerId, membershipId, null, null, amount, method, date, receiptNo, false);
    }

    public static Payment forSubscription(int customerId, int subscriptionId, BigDecimal amount,
                                          PaymentMethod method, String date, String receiptNo) {
        return new Payment(0, customerId, null, subscriptionId, null, amount, method, date, receiptNo, false);
    }

    public static Payment forSession(int customerId, int sessionId, BigDecimal amount,
                                     PaymentMethod method, String date, String receiptNo) {
        return new Payment(0, customerId, null, null, sessionId, amount, method, date, receiptNo, false);
    }

    public int getId() {
        return id;
    }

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
        FieldRules.requirePositive(customerId, "Payment.customerId");
        this.customerId = customerId;
    }

    public Integer getMembershipId() {
        return membershipId;
    }

    public void setMembershipId(Integer membershipId) {
        requireSingleLink(membershipId, "membershipId");
        this.membershipId = membershipId;
    }

    public Integer getSubscriptionId() {
        return subscriptionId;
    }

    public void setSubscriptionId(Integer subscriptionId) {
        requireSingleLink(subscriptionId, "subscriptionId");
        this.subscriptionId = subscriptionId;
    }

    public Integer getSessionId() {
        return sessionId;
    }

    public void setSessionId(Integer sessionId) {
        requireSingleLink(sessionId, "sessionId");
        this.sessionId = sessionId;
    }

    private void requireSingleLink(Integer value, String fieldName) {
        if (value == null) {
            return;
        }
        if (value.intValue() <= 0) {
            throw new InvalidFieldException("The " + linkName(fieldName)
                    + " this payment points at must be a positive id (got: " + value + ")");
        }
        Integer other = null;
        String otherName = null;
        if (!"membershipId".equals(fieldName) && membershipId != null) {
            other = membershipId;
            otherName = "membershipId";
        } else if (!"subscriptionId".equals(fieldName) && subscriptionId != null) {
            other = subscriptionId;
            otherName = "subscriptionId";
        } else if (!"sessionId".equals(fieldName) && sessionId != null) {
            other = sessionId;
            otherName = "sessionId";
        }
        if (other != null && !other.equals(value)) {
            throw new InvalidFieldException("Payment #" + id + " already covers " + linkName(otherName)
                    + " #" + other + ", so it cannot also cover " + linkName(fieldName) + " #" + value);
        }
    }

    private static String linkName(String field) {
        return switch (field) {
            case "membershipId" -> "membership";
            case "subscriptionId" -> "subscription";
            case "sessionId" -> "session";
            default -> "item";
        };
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        FieldRules.requirePositive(amount, "Payment.amount");
        FieldRules.requireAtMostTwoDecimals(amount, "Payment.amount");
        this.amount = amount;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public void setMethod(PaymentMethod method) {
        if (method == null) {
            throw new InvalidFieldException("Payment.method is required");
        }
        this.method = method;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        FieldRules.requireIsoDate(date, "Payment.date");
        this.date = date.trim();
    }

    public void setStoredDate(String storedDate) {
        this.date = storedDate;
    }

    public String getReceiptNo() {
        return receiptNo;
    }

    public void setReceiptNo(String receiptNo) {
        FieldRules.requireNotBlank(receiptNo, "Payment.receiptNo");
        this.receiptNo = receiptNo.trim();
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
        FieldRules.requireOptionalIsoDate(voidedDate, "Payment.voidedDate");
        this.voidedDate = voidedDate == null ? null : voidedDate.trim();
    }

    public BigDecimal getPreviousAmount() {
        return previousAmount;
    }

    public void setPreviousAmount(BigDecimal previousAmount) {
        this.previousAmount = previousAmount;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Payment payment = (Payment) o;
        return id != 0 && id == payment.id;
    }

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
