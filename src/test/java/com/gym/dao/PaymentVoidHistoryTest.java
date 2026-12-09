package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Payment;
import com.gym.ui.I18n;
import com.gym.model.PaymentMethod;
import com.gym.model.PlanType;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Rule 19: a voided payment is history. The correction is the void fields plus a replacement
 * payment, so an un-void or an amount edit on a voided row would be a second route to the same end
 * and would leave two audit trails that disagree.
 *
 * Before this test, PaymentDao.update allowed both, so a receipt could be made live again or
 * rewritten after it had been voided.
 */
class PaymentVoidHistoryTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-payment-void-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    private static Membership sellMembership(int index) throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(customers.size() > index, "seeded customers expected");
        int customerId = customers.get(index).getId();
        return new MembershipDao().insert(new Membership(0, customerId, PlanType.MONTHLY,
                new BigDecimal("500.00"), LocalDate.now().toString(),
                LocalDate.now().plusMonths(1).toString(), MembershipStatus.ACTIVE, 0));
    }

    private static Payment paymentFor(Membership membership, String amount, String receiptNo) {
        return new Payment(0, membership.getCustomerId(), membership.getId(), null, null,
                new BigDecimal(amount), PaymentMethod.CASH, LocalDate.now().toString(), receiptNo, false);
    }

    private static Payment voided(PaymentDao dao, Payment live) throws Exception {
        Payment current = dao.findById(live.getId());
        current.setPreviousAmount(current.getAmount());
        current.setVoided(true);
        current.setVoidReason("entered twice");
        current.setVoidedDate(LocalDate.now().toString());
        dao.update(current);
        return dao.findById(live.getId());
    }

    @Test
    void aVoidedPaymentCannotBeMadeLiveAgain() throws Exception {
        PaymentDao dao = new PaymentDao();
        Membership membership = sellMembership(0);
        Payment live = dao.insert(paymentFor(membership, "100.00", "R-VOID-1"));
        Payment voided = voided(dao, live);

        voided.setVoided(false);
        ValidationException refused = assertThrows(ValidationException.class, () -> dao.update(voided));
        assertEquals(I18n.tr("payment.error.voidedImmutable", live.getId()),
                refused.getMessage(),
                "the refusal is the sentence an operator reads, not a spec reference");

        // The row on disk is still voided: the refusal did not half-apply.
        assertTrue(dao.findById(live.getId()).isVoided());
    }

    @Test
    void theAmountOfAVoidedPaymentCannotBeEdited() throws Exception {
        PaymentDao dao = new PaymentDao();
        Membership membership = sellMembership(1);
        Payment live = dao.insert(paymentFor(membership, "150.00", "R-VOID-2"));
        Payment voided = voided(dao, live);

        voided.setAmount(new BigDecimal("1500.00"));
        ValidationException refused = assertThrows(ValidationException.class, () -> dao.update(voided));
        assertEquals(I18n.tr("payment.error.voidedAmount", live.getId(),
                        dao.findById(live.getId()).getAmount().toPlainString()),
                refused.getMessage(),
                "the refusal names the amount that cannot change");

        assertEquals(0, new BigDecimal("150.00").compareTo(dao.findById(live.getId()).getAmount()));
    }

    @Test
    void reSavingAVoidedPaymentUnchangedIsStillAllowed() throws Exception {
        PaymentDao dao = new PaymentDao();
        Membership membership = sellMembership(2);
        Payment live = dao.insert(paymentFor(membership, "75.00", "R-VOID-3"));
        Payment voided = voided(dao, live);

        // Reading a voided row and saving it back untouched must not explode, or every screen
        // that touches payments would start failing on historic rows.
        voided.setVoidReason("entered twice (corrected note)");
        dao.update(voided);

        assertEquals("entered twice (corrected note)", dao.findById(live.getId()).getVoidReason());
    }

    @Test
    void aLivePaymentCanStillBeCorrected() throws Exception {
        PaymentDao dao = new PaymentDao();
        Membership membership = sellMembership(3);
        Payment live = dao.insert(paymentFor(membership, "50.00", "R-VOID-4"));

        live.setAmount(new BigDecimal("60.00"));
        dao.update(live);

        assertEquals(0, new BigDecimal("60.00").compareTo(dao.findById(live.getId()).getAmount()));
    }
}
