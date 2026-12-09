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

public final class MembershipSales {

    private static final int RECEIPT_ATTEMPTS = 3;

    private MembershipSales() {
    }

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
        LocalDate base = MembershipDao.termBase(latestEnd(customerId), today);
        Membership sold = new MembershipDao().insert(new Membership(0, customerId, plan, price,
                base.toString(), base.plusDays(planDays(plan)).toString(),
                MembershipStatus.ACTIVE, 0));
        String receiptNo;
        try {
            receiptNo = recordSalePayment(sold, price, method);
        } catch (DatabaseException | ValidationException failed) {
            try {
                new MembershipDao().delete(sold.getId());
            } catch (DatabaseException | ValidationException ignored) {
            }
            throw failed;
        }
        return new Sale(sold, receiptNo);
    }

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

    private static String planLabel(PlanType plan) {
        return switch (plan) {
            case MONTHLY -> I18n.tr("membership.plan.monthly");
            case QUARTERLY -> I18n.tr("membership.plan.quarterly");
            case YEARLY -> I18n.tr("membership.plan.yearly");
        };
    }

    public static int planDays(PlanType plan) {
        return switch (plan) {
            case MONTHLY -> 30;
            case QUARTERLY -> 90;
            case YEARLY -> 365;
        };
    }
}
