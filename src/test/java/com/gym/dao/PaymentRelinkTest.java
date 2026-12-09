package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.PermissionDeniedException;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Payment;
import com.gym.ui.I18n;
import com.gym.model.PaymentMethod;
import com.gym.model.Permission;
import com.gym.model.PlanType;
import com.gym.model.StaffRole;
import com.gym.ui.Data;
import com.gym.ui.SessionContext;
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
 * A settled payment's member and target are its identity, and how it was taken is a manager's
 * correction rather than a desk write.
 *
 * <p>Before this test, {@code PaymentDao.update} asked the matrix about the amount and the void and
 * about nothing else, so a staff account could move a saved payment onto another member's term, or
 * turn a cash payment into a card one, or renumber the receipt - the ledger rewritten after the
 * fact with no trace and no refusal. What is refused to every role is the link, because the
 * audit-clean route for a wrongly linked payment is rule 19's void plus a replacement.
 */
class PaymentRelinkTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-payment-relink-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    /** An agreement on the given seeded member, so a payment has something to settle. */
    private static Membership sellAgreement(int customerIndex) throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(customers.size() > customerIndex, "seeded customers expected");
        return new MembershipDao().insert(new Membership(0, customers.get(customerIndex).getId(),
                PlanType.MONTHLY, new BigDecimal("500.00"), LocalDate.now().toString(),
                LocalDate.now().plusMonths(1).toString(), MembershipStatus.ACTIVE, 0));
    }

    /** A saved cash payment of 120.00 against the agreement. */
    private static Payment savedPayment(Membership agreement, String receiptNo) throws Exception {
        Payment payment = new Payment(0, agreement.getCustomerId(), agreement.getId(), null, null,
                new BigDecimal("120.00"), PaymentMethod.CASH, LocalDate.now().toString(),
                receiptNo, false);
        return new PaymentDao().insert(payment);
    }

    /** The row as it is stored, so an edit starts from the database's own copy. */
    private static Payment stored(int id) throws Exception {
        Payment payment = new PaymentDao().findById(id);
        assertTrue(payment != null, "payment #" + id + " should be stored");
        return payment;
    }

    @Test
    void aStaffAccountCannotMoveAPaymentToAnotherMember() throws Exception {
        Membership first = sellAgreement(0);
        Membership second = sellAgreement(1);
        Payment payment = savedPayment(first, "RELINK-" + System.nanoTime());

        SessionContext.signedIn("desk", StaffRole.STAFF);
        Payment moved = stored(payment.getId());
        moved.setCustomerId(second.getCustomerId());
        moved.setMembershipId(second.getId());

        ValidationException refused = assertThrows(ValidationException.class,
                () -> new PaymentDao().update(moved));
        assertTrue(refused.getMessage().contains("cannot be moved"), refused.getMessage());
        assertTrue(refused.getMessage().contains("void it and record the new payment"),
                refused.getMessage());
        // The row is where it was: a refusal that still wrote half the change would be worse than
        // the hole it closes.
        Payment after = stored(payment.getId());
        assertEquals(first.getCustomerId(), after.getCustomerId());
        assertEquals(first.getId(), after.getMembershipId());
    }

    @Test
    void aStaffAccountCannotTurnACashPaymentIntoACardPayment() throws Exception {
        Membership agreement = sellAgreement(0);
        Payment payment = savedPayment(agreement, "RELINK-" + System.nanoTime());

        SessionContext.signedIn("desk", StaffRole.STAFF);
        Payment edited = stored(payment.getId());
        edited.setMethod(PaymentMethod.CARD);

        PermissionDeniedException refused = assertThrows(PermissionDeniedException.class,
                () -> new PaymentDao().update(edited));
        assertEquals(Permission.PAYMENT_CORRECT, refused.permission());
        assertTrue(refused.getMessage().contains("correct a settled payment"), refused.getMessage());
        assertEquals(PaymentMethod.CASH, stored(payment.getId()).getMethod());
    }

    @Test
    void aStaffAccountCannotRenumberTheReceipt() throws Exception {
        Membership agreement = sellAgreement(0);
        Payment payment = savedPayment(agreement, "RELINK-" + System.nanoTime());

        SessionContext.signedIn("desk", StaffRole.STAFF);
        Payment edited = stored(payment.getId());
        String original = edited.getReceiptNo();
        edited.setReceiptNo("REC-9999");

        PermissionDeniedException refused = assertThrows(PermissionDeniedException.class,
                () -> new PaymentDao().update(edited));
        assertEquals(Permission.PAYMENT_CORRECT, refused.permission());
        assertEquals(original, stored(payment.getId()).getReceiptNo());
    }

    @Test
    void aManagerCorrectsHowAPaymentWasTaken() throws Exception {
        Membership agreement = sellAgreement(0);
        Payment payment = savedPayment(agreement, "RELINK-" + System.nanoTime());
        String correctedReceipt = "REC-CORRECT-" + payment.getId();

        SessionContext.signedIn("manager", StaffRole.MANAGER);
        Payment edited = stored(payment.getId());
        edited.setMethod(PaymentMethod.CARD);
        edited.setReceiptNo(correctedReceipt);
        new PaymentDao().update(edited);

        Payment after = stored(payment.getId());
        assertEquals(PaymentMethod.CARD, after.getMethod());
        assertEquals(correctedReceipt, after.getReceiptNo());
        assertEquals(0, new BigDecimal("120.00").compareTo(after.getAmount()),
                "a correction does not touch the money");
    }

    @Test
    void aVoidedPaymentKeepsItsMethodAndReceipt() throws Exception {
        Membership agreement = sellAgreement(0);
        Payment payment = savedPayment(agreement, "RELINK-" + System.nanoTime());

        SessionContext.signedIn("manager", StaffRole.MANAGER);
        Payment voided = stored(payment.getId());
        voided.setPreviousAmount(voided.getAmount());
        voided.setVoided(true);
        voided.setVoidReason("entered twice");
        voided.setVoidedDate(LocalDate.now().toString());
        new PaymentDao().update(voided);
        String receipt = stored(payment.getId()).getReceiptNo();

        Payment rewritten = stored(payment.getId());
        rewritten.setReceiptNo("REC-9998");
        ValidationException refused = assertThrows(ValidationException.class,
                () -> new PaymentDao().update(rewritten));
        assertEquals(I18n.tr("payment.error.voidedSettlement", payment.getId()),
                refused.getMessage(),
                "the refusal is the sentence an operator reads, not a spec reference");
        assertEquals(receipt, stored(payment.getId()).getReceiptNo());
    }
}
