package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Represents a payment transaction made by a customer.
 *
 * <p>Rule 12 says a payment links exactly one charge, and rule 19 says the ledger is never deleted,
 * only voided with a reason. The setters enforce the first half of rule 12 where the value is
 * assigned: a second non-null link is refused, so a payment can never carry two targets. The DAO
 * keeps its own XOR check, which also refuses a payment with no link at all, because that question
 * belongs to the row and not to the object.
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

    /**
     * Builds a payment from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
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

    /**
     * The one dispatch the three named factories existed for: the charge fills in its own customer,
     * its own amount and its own foreign key, so a caller holding a {@link Billable} never asks which
     * of the three it has.
     *
     * @param target the membership, subscription or session being paid for
     * @param method how the customer paid
     * @param date the day of the payment, {@code yyyy-MM-dd}
     * @param receiptNo the receipt number, unique across the ledger
     * @return a payment that links exactly that one charge
     * @throws InvalidFieldException when the target's amount is not payable or a value is malformed
     */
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
            throw new IllegalStateException("Payment id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public int getCustomerId() {
        return customerId;
    }

    /**
     * Sets the member who paid. Rule 12 also says this has to match the linked charge's customer;
     * that comparison needs the other row, so it stays in {@code PaymentDao}.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "Payment.customerId");
        this.customerId = customerId;
    }

    public Integer getMembershipId() {
        return membershipId;
    }

    /**
     * Links the membership this payment settles.
     *
     * @throws InvalidFieldException when the id is present but not positive, or when the payment
     *     already links another charge
     */
    public void setMembershipId(Integer membershipId) {
        requireSingleLink(membershipId, "membershipId");
        this.membershipId = membershipId;
    }

    public Integer getSubscriptionId() {
        return subscriptionId;
    }

    /**
     * Links the trainer subscription this payment settles.
     *
     * @throws InvalidFieldException when the id is present but not positive, or when the payment
     *     already links another charge
     */
    public void setSubscriptionId(Integer subscriptionId) {
        requireSingleLink(subscriptionId, "subscriptionId");
        this.subscriptionId = subscriptionId;
    }

    public Integer getSessionId() {
        return sessionId;
    }

    /**
     * Links the single session this payment settles.
     *
     * @throws InvalidFieldException when the id is present but not positive, or when the payment
     *     already links another charge
     */
    public void setSessionId(Integer sessionId) {
        requireSingleLink(sessionId, "sessionId");
        this.sessionId = sessionId;
    }

    /**
     * Rule 12 at assignment: the link being set may be the payment's only one. A second, different
     * link is refused rather than silently replacing the first.
     */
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

    /**
     * Sets the amount paid.
     *
     * @throws InvalidFieldException when the value is missing, not positive, or carries more than
     *     two decimal places
     */
    public void setAmount(BigDecimal amount) {
        FieldRules.requirePositive(amount, "Payment.amount");
        FieldRules.requireAtMostTwoDecimals(amount, "Payment.amount");
        this.amount = amount;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    /**
     * Sets how the customer paid.
     *
     * @throws InvalidFieldException when the value is null
     */
    public void setMethod(PaymentMethod method) {
        if (method == null) {
            throw new InvalidFieldException("Payment.method is required");
        }
        this.method = method;
    }

    public String getDate() {
        return date;
    }

    /**
     * Sets the day of the payment.
     *
     * @throws InvalidFieldException when the value is missing or not a yyyy-MM-dd date
     */
    public void setDate(String date) {
        FieldRules.requireIsoDate(date, "Payment.date");
        this.date = date.trim();
    }

    /**
     * Stores the date column exactly as the database holds it, without the check {@link #setDate}
     * makes.
     *
     * <p>This is the DAO's read path, not a write path: a payment row is a record of money that
     * was taken, and a column an import or an older build left unreadable must not stop the
     * ledger from loading. {@code PaymentDao.mapRow} falls back to this when {@link #setDate}
     * refuses the stored text, so the row stays visible with its unreadable date and every
     * figure reads it through {@link com.gym.dao.PaymentDao#dayOf(Payment)}, which answers
     * {@code null} for a date it cannot parse. Writes still go through {@link #setDate}, and
     * {@code PaymentDao.validate} still refuses a malformed date on its way to the table.
     *
     * @param storedDate the column as stored; null reads as no date
     */
    public void setStoredDate(String storedDate) {
        this.date = storedDate;
    }

    public String getReceiptNo() {
        return receiptNo;
    }

    /**
     * Sets the receipt number. Uniqueness across the ledger is the DAO's question, because it is the
     * only place that can see the other rows.
     *
     * @throws InvalidFieldException when the value is missing or blank
     */
    public void setReceiptNo(String receiptNo) {
        FieldRules.requireNotBlank(receiptNo, "Payment.receiptNo");
        this.receiptNo = receiptNo.trim();
    }

    public boolean isVoided() {
        return voided;
    }

    /**
     * Marks the payment as voided. Rule 19 keeps the row and records why, so a void is paired with
     * {@link #setVoidReason(String)} and {@link #setVoidedDate(String)} by the workflow that voids it.
     */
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

    /**
     * Sets the day the payment was voided.
     *
     * @throws InvalidFieldException when a non-blank value is not a yyyy-MM-dd date
     */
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

    /**
     * Identity equality: two entities are the same row only once both are saved, so an unsaved
     * payment never equals every other unsaved one.
     */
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
