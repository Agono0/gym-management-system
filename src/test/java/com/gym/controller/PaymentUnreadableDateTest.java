package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.PaymentDao;
import com.gym.exception.InvalidFieldException;
import com.gym.model.Customer;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Payment;
import com.gym.model.PaymentMethod;
import com.gym.model.PlanType;
import com.gym.model.StaffRole;
import com.gym.ui.Data;
import com.gym.ui.Money;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A payment row with a date the model cannot read does not take the screens down with it.
 *
 * <p>The row mapper used to set every column through the model's own setters, so one
 * {@code payment_date} an import left as text made {@code findAll()} throw from inside the row
 * loop: the register (ledger, today's card, the unpaid card and the receipt number a new payment
 * needs), the dashboard, the agreements screen and the CLI all failed to load, each with a retry
 * that could only fail again. The row is money that was taken; it has to load.
 *
 * <p>It now loads with its column as stored, and every figure reads the day through
 * {@link PaymentDao#dayOf(Payment)}, which answers null for a date it cannot parse. So the two
 * revenue cards skip the row and agree with each other, and the balance still counts the money:
 * a payment whose date is unreadable was still paid.
 */
class PaymentUnreadableDateTest {

    private static final LocalDate TODAY = LocalDate.now();
    private static Path tempDir;
    private static int customerId;
    private static int membershipId;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-payment-unreadable-date");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
        SessionContext.signedIn("owner", StaffRole.ADMIN);

        // Through SQL rather than PaymentDao.delete: delete is an operator action that asks the
        // signed-in role for PAYMENT_VOID first, so a fixture that called it would fail on who
        // happens to be signed in when the class boots, not on the rule under test. The cleanup
        // prepares a database; it is not the desk deleting receipts.
        try (Connection connection = DatabaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement("DELETE FROM payments")) {
            statement.executeUpdate();
        }
        PaymentDao payments = new PaymentDao();
        Customer customer = new CustomerDao().findAll().get(0);
        customerId = customer.getId();
        Membership agreement = new MembershipDao().insert(new Membership(0, customerId,
                PlanType.MONTHLY, new BigDecimal("350.00"), TODAY.toString(),
                TODAY.plusMonths(1).toString(), MembershipStatus.ACTIVE, 0));
        membershipId = agreement.getId();
        payments.insert(Payment.forMembership(customerId, membershipId, new BigDecimal("100.00"),
                PaymentMethod.CASH, TODAY.toString(), "DATE-READABLE"));
        Payment unreadable = payments.insert(Payment.forMembership(customerId, membershipId,
                new BigDecimal("50.00"), PaymentMethod.CASH, TODAY.toString(), "DATE-UNREADABLE"));
        storeRawDate(unreadable.getId(), "not-a-date");
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    @Test
    void theLedgerLoadsWithTheRowAndItsStoredDate() throws Exception {
        List<Payment> payments = new PaymentDao().findAll();
        assertEquals(2, payments.size(), "both rows load instead of the read throwing");
        Payment unreadable = payments.stream()
                .filter(payment -> "DATE-UNREADABLE".equals(payment.getReceiptNo()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("the unreadable row is in the list"));
        assertEquals("not-a-date", unreadable.getDate(), "the column is kept as stored");
        assertNull(PaymentDao.dayOf(unreadable), "and the shared rule cannot read a day from it");
        System.out.println("Loaded rows=" + payments.size() + " | unreadable row keeps ["
                + unreadable.getDate() + "] | dayOf=" + PaymentDao.dayOf(unreadable));
    }

    @Test
    void bothRevenueCardsSkipItAndAgree() throws Exception {
        List<Payment> payments = new PaymentDao().findAll();
        BigDecimal register = PaymentController.revenueOn(payments, TODAY);
        BigDecimal dashboard = DashboardController.revenue(payments, TODAY, 14).today();
        System.out.println("Today revenue with one unreadable date: register="
                + register.toPlainString() + " | dashboard=" + dashboard.toPlainString()
                + " | " + Money.format(register));
        assertEquals(0, new BigDecimal("100.00").compareTo(register),
                "the readable row is the day's takings");
        assertEquals(0, register.compareTo(dashboard), "and the two screens agree on it");
    }

    @Test
    void theMoneyStillCountsTowardTheBalance() throws Exception {
        BigDecimal owed = new PaymentDao().outstandingForMembership(membershipId);
        System.out.println("Owed on a 350.00 agreement after 100.00 + 50.00 taken: "
                + owed.toPlainString());
        assertEquals(0, new BigDecimal("200.00").compareTo(owed),
                "an unreadable date is a broken column, not a lost payment");
    }

    @Test
    void aMalformedDateIsStillRefusedOnTheWayIn() {
        assertThrows(InvalidFieldException.class, () -> Payment.forMembership(customerId,
                        membershipId, new BigDecimal("1.00"), PaymentMethod.CASH, "not-a-date",
                        "DATE-REFUSED"),
                "the write path keeps the check the read path now survives");
    }

    /** Writes the column as an imported row arrives: unnormalised, straight into the table. */
    private static void storeRawDate(int paymentId, String storedDate) throws Exception {
        try (Connection connection = DatabaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "UPDATE payments SET payment_date = ? WHERE id = ?")) {
            statement.setString(1, storedDate);
            statement.setInt(2, paymentId);
            statement.executeUpdate();
        }
    }
}
