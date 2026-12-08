package com.gym.model;

import java.math.BigDecimal;

/**
 * Something a payment can settle: a membership, a trainer subscription or a single session.
 *
 * <p>Rule 12 says a payment links exactly one of the three, and rule 6 sums what is still owed
 * across all three. Before this interface both rules were written against the concrete types:
 * {@code Payment.forMembership}, {@code forSubscription} and {@code forSession} were three parallel
 * factories called at eleven sites, and the outstanding-balance loop read {@code getPrice()} or
 * {@code getRatePerPeriod()} and branched on which of the three it was holding, twice, in
 * {@code GymRulesHelper} and again in {@code PaymentController}.
 *
 * <p>A charge now answers for itself: it knows its customer, what it costs, what to call itself on
 * a receipt, and which of a payment's three foreign keys it occupies. Nothing about the three
 * entities changes, and every DAO check stays where it is.
 */
public interface Billable {

    /** The customer this charge belongs to, the value a payment must match (rule 12). */
    int customerId();

    /**
     * What is still chargeable for this charge, in the charge's own money field: a membership's
     * price, a subscription's rate per period, or a session's price, which is zero when a
     * subscription covers it (rule 11).
     */
    BigDecimal amountDue();

    /** A short label for a receipt line, such as "Membership #12 (MONTHLY)". */
    String billingLabel();

    /**
     * Occupies the one foreign key this charge owns on the payment, and leaves the other two empty,
     * so rule 12's "exactly one link" holds by construction rather than by a count afterwards.
     *
     * @throws com.gym.exception.InvalidFieldException when the payment already links another charge
     */
    void linkInto(Payment payment);
}
