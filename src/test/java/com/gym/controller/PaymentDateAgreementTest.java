package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.PaymentDao;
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

class PaymentDateAgreementTest {

    private static final LocalDate TODAY = LocalDate.now();
    private static final BigDecimal LEDGER_TOTAL = new BigDecimal("350.00");
    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-payment-date-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
        SessionContext.signedIn("owner", StaffRole.ADMIN);

        PaymentDao payments = new PaymentDao();
        for (Payment seeded : payments.findAll()) {
            payments.delete(seeded.getId());
        }
        Membership agreement = new MembershipDao().insert(new Membership(0, firstCustomerId(),
                PlanType.MONTHLY, LEDGER_TOTAL, TODAY.toString(), TODAY.plusMonths(1).toString(),
                MembershipStatus.ACTIVE, 0));
        payments.insert(new Payment(0, agreement.getCustomerId(), agreement.getId(), null, null,
                new BigDecimal("100.00"), PaymentMethod.CASH, TODAY.toString(), "DATE-CLEAN", false));
        Payment padded = payments.insert(new Payment(0, agreement.getCustomerId(), agreement.getId(),
                null, null, new BigDecimal("250.00"), PaymentMethod.CASH, TODAY.toString(),
                "DATE-PADDED", false));
        storeRawDate(padded.getId(), " " + TODAY + " ");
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
    void bothScreensCountAPaymentDatedTodayTheSameWay() throws Exception {
        List<Payment> payments = new PaymentDao().findAll();
        Payment padded = payments.stream()
                .filter(payment -> "DATE-PADDED".equals(payment.getReceiptNo()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("the padded row is in the table"));
        assertEquals(TODAY.toString(), padded.getDate(),
                "the padded column is normalised on the way in, which is why only an outside write"
                        + " produces one");

        BigDecimal asTheRegisterCountedIt = BigDecimal.ZERO;
        for (Payment payment : payments) {
            if (!payment.isVoided() && TODAY.toString().equals(payment.getDate())) {
                asTheRegisterCountedIt = asTheRegisterCountedIt.add(payment.getAmount());
            }
        }
        BigDecimal asTheDashboardCountedIt = DashboardController.revenue(payments, TODAY, 14).today();
        BigDecimal asTheRegisterCountsItNow = PaymentController.revenueOn(payments, TODAY);

        System.out.println("Payments dated " + TODAY + ": ledger=" + LEDGER_TOTAL.toPlainString()
                + " | register by exact string equality=" + asTheRegisterCountedIt.toPlainString()
                + " | dashboard=" + asTheDashboardCountedIt.toPlainString()
                + " | register now=" + asTheRegisterCountsItNow.toPlainString());

        assertEquals(0, LEDGER_TOTAL.compareTo(asTheDashboardCountedIt),
                "the dashboard counts both rows");
        assertEquals(0, asTheDashboardCountedIt.compareTo(asTheRegisterCountsItNow),
                "the two screens agree on the day's revenue");
        assertEquals("EGP 350.00", Money.format(asTheRegisterCountsItNow),
                "the card reads the day's takings");
    }

    @Test
    void aPaddedColumnIsWhatUsedToSplitTheTwoScreens() throws Exception {
        try (Connection connection = DatabaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT payment_date FROM payments WHERE receipt_no = ?")) {
            statement.setString(1, "DATE-PADDED");
            try (var rows = statement.executeQuery()) {
                assertTrue(rows.next(), "the padded row is in the table");
                String stored = rows.getString(1);
                assertNotEquals(TODAY.toString(), stored,
                        "the padding has to defeat the old comparison, or this test proves nothing");
                assertEquals(TODAY, LocalDate.parse(stored.trim()),
                        "and parsing it is what the dashboard did");
                System.out.println("Stored column [" + stored + "]: equals today="
                        + TODAY.toString().equals(stored) + " | parsed=" + LocalDate.parse(stored.trim()));
            }
        }
    }

    private static void storeRawDate(int paymentId, String storedDate) throws Exception {
        try (Connection connection = DatabaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "UPDATE payments SET payment_date = ? WHERE id = ?")) {
            statement.setString(1, storedDate);
            statement.setInt(2, paymentId);
            statement.executeUpdate();
        }
    }

    private static int firstCustomerId() throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(!customers.isEmpty(), "seeded customers expected");
        return customers.get(0).getId();
    }
}
