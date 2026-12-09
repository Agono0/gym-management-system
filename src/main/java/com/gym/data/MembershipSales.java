package com.gym.data;

import com.gym.dao.MembershipDao;
import com.gym.dao.PaymentDao;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Payment;
import com.gym.model.PaymentMethod;
import com.gym.model.PlanCatalogue;
import com.gym.model.PlanType;
import com.gym.ui.I18n;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Selling a plan: the agreement and the money it takes, in one place.
 *
 * <p>The desk sells a plan and takes the payment for it in the same moment, so both rows are
 * written here. Keeping the two writes together is what makes a sale show up in the day's
 * revenue: the dashboard sums {@code payments}, so an agreement without its payment is a sale
 * that never happened as far as the money figures are concerned.
 *
 * <p>The price of a new agreement is the plan's own price ({@link PlanCatalogue}), never the
 * price of the last agreement sold on it: a comped or discounted row is a fact about one sale,
 * and copying it into the next one gives the plan away. A plan that carries no price is refused
 * by name rather than sold at whatever sold last.
 */
public final class MembershipSales {

    /** How many times a sale retries when another insert takes its receipt number first. */
    private static final int RECEIPT_ATTEMPTS = 3;

    private MembershipSales() {
    }

    /**
     * Sells {@code plan} to {@code customerId} starting today, and records the money it takes.
     *
     * @param customerId the customer buying the plan
     * @param plan the plan being sold
     * @return the agreement that was inserted
     * @throws DatabaseException when the insert fails
     * @throws ValidationException when the plan has no price on record, or the DAO refuses a row
     */
    public record Sale(Membership membership, String receiptNo) {
    }

    public static Membership sell(int customerId, PlanType plan)
            throws DatabaseException, ValidationException {
        return sellForReceipt(customerId, plan).membership();
    }

    public static Sale sellForReceipt(int customerId, PlanType plan)
            throws DatabaseException, ValidationException {
        return sellForReceipt(customerId, plan, PaymentMethod.CARD);
    }

    public static Sale sellForReceipt(int customerId, PlanType plan, PaymentMethod method)
            throws DatabaseException, ValidationException {
        // The member row decides whether there is a member to sell to. A deleted or suspended
        // member has to be reinstated first: rule 4 keeps the record, and rule 14 put the person
        // out, so a new agreement for them would be a plan nobody is allowed to attend.
        com.gym.model.Customer buyer = new com.gym.dao.CustomerDao().findById(customerId);
        if (buyer == null) {
            throw new ValidationException(I18n.tr("member.error.notFound", customerId));
        }
        com.gym.model.CustomerStatus buyerStatus = buyer.getStatus() == null
                ? com.gym.model.CustomerStatus.ACTIVE : buyer.getStatus();
        if (buyerStatus == com.gym.model.CustomerStatus.INACTIVE) {
            throw new ValidationException(I18n.tr("sale.error.memberDeleted", buyer.getFullName()));
        }
        if (buyerStatus == com.gym.model.CustomerStatus.SUSPENDED) {
            throw new ValidationException(
                    I18n.tr("sale.error.memberSuspended", buyer.getFullName()));
        }
        BigDecimal price = PlanCatalogue.priceOf(plan)
                .orElseThrow(() -> new ValidationException(
                        I18n.tr("sale.error.noPlanPrice", planLabel(plan))));
        LocalDate today = LocalDate.now();
        // A member who is still in term buys the next term on top of what they have left; one
        // whose agreement has lapsed starts again today.
        LocalDate base = MembershipDao.termBase(latestEnd(customerId), today);
        Membership sold = new MembershipDao().insert(new Membership(0, customerId, plan, price,
                base.toString(), base.plusDays(planDays(plan)).toString(),
                MembershipStatus.ACTIVE, 0));
        String receiptNo;
        try {
            receiptNo = recordSalePayment(sold, price, method);
        } catch (DatabaseException | ValidationException failed) {
            // The agreement and its money are one act: if the payment cannot be written, the
            // agreement goes with it rather than leaving a sale nobody paid for.
            try {
                new MembershipDao().delete(sold.getId());
            } catch (DatabaseException | ValidationException ignored) {
                // The payment failure is the one worth reporting; the sale row is reported below.
            }
            throw failed;
        }
        return new Sale(sold, receiptNo);
    }

    /**
     * The latest expiry among a customer's live agreements, so a new term stacks on the time the
     * member actually has left.
     *
     * @param customerId the customer buying the plan
     * @return the latest expiry, or null when the customer holds no live agreement
     * @throws DatabaseException when the agreements cannot be read
     */
    private static LocalDate latestEnd(int customerId) throws DatabaseException {
        LocalDate latest = null;
        for (Membership membership : new MembershipDao().findByCustomerId(customerId)) {
            if (membership.getStatus() == MembershipStatus.CANCELLED
                    || membership.getEndDate() == null
                    || membership.getEndDate().isBlank()) {
                continue;
            }
            LocalDate end = LocalDate.parse(membership.getEndDate());
            if (latest == null || end.isAfter(latest)) {
                latest = end;
            }
        }
        return latest;
    }

    /**
     * Writes the payment a sale takes: the full price, today, on the desk's cash method, linked
     * to the agreement it pays for (rule 12 XOR, rule 6 outstanding).
     *
     * @param sold the agreement just inserted
     * @param price the amount the desk took
     * @return the receipt number the payment was written under
     * @throws DatabaseException when no payment row can be inserted
     * @throws ValidationException when the DAO refuses the row
     */
    private static String recordSalePayment(Membership sold, BigDecimal price,
            PaymentMethod method) throws DatabaseException, ValidationException {
        String today = LocalDate.now().toString();
        PaymentDao dao = new PaymentDao();
        ValidationException lastRefusal = null;
        for (int attempt = 0; attempt < RECEIPT_ATTEMPTS; attempt++) {
            List<Payment> existing = dao.findAll();
            String receipt = PaymentDao.nextReceiptNumber(existing);
            Payment payment = Payment.forMembership(sold.getCustomerId(), sold.getId(), price,
                    method == null ? PaymentMethod.CARD : method, today, receipt);
            try {
                dao.insert(payment);
                return receipt;
            } catch (ValidationException refusal) {
                if (!PaymentDao.isDuplicateReceipt(refusal)) {
                    throw refusal;
                }
                lastRefusal = refusal;
            }
        }
        throw lastRefusal == null
                ? new ValidationException("Could not allocate a receipt number")
                : lastRefusal;
    }

    /** The plan's name as the operator reads it, for the refusals a sale gives by name. */
    private static String planLabel(PlanType plan) {
        return switch (plan) {
            case MONTHLY -> I18n.tr("membership.plan.monthly");
            case QUARTERLY -> I18n.tr("membership.plan.quarterly");
            case YEARLY -> I18n.tr("membership.plan.yearly");
        };
    }

    /**
     * The days a plan runs for: the same arithmetic every screen uses.
     *
     * @param plan the plan
     * @return its length in days
     */
    public static int planDays(PlanType plan) {
        return switch (plan) {
            case MONTHLY -> 30;
            case QUARTERLY -> 90;
            case YEARLY -> 365;
        };
    }
}
