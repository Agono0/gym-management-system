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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A KPI total is the ledger's total.
 *
 * <p>The dashboard added the day's payments with {@code double}, and the plans screen averaged plan
 * prices the same way, so a total that is exactly EGP 30,600.00 came out as 30,600.000000000007 -
 * a figure that agrees with the rows it was added from only after a formatter hides the drift, and
 * that a comparison, a delta badge or an export reads as a different number.
 *
 * <p>The fixture is 20 payments of 849.95 plus one of 13,601.00: exactly 30,600.00, and a double
 * sum of 30,600.000000000007. The first assertion proves the fixture really drifts, so the second
 * one is not passing on a case that could never have failed.
 */
class KpiMoneyTotalTest {

    private static final String[] AMOUNTS = amounts();
    private static Path tempDir;

    /** Twenty 849.95 payments and one 13,601.00 payment: exactly 30,600.00. */
    private static String[] amounts() {
        List<String> values = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            values.add("849.95");
        }
        values.add("13601.00");
        return values.toArray(new String[0]);
    }

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        // The fixture clears the seeded payments, which the matrix only lets a manager or an
        // admin do. The class signs itself in instead of leaning on whoever the previous test
        // left signed in: SessionContext is one per JVM, so a test that relies on that passes
        // or fails depending on which class the runner happened to pick first.
        SessionContext.signedIn("kpi fixture", StaffRole.ADMIN);
        tempDir = Files.createTempDirectory("gym-kpi-money-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
        // The seeded rows are someone else's money: clear them so the total under test is the
        // fixture's own, and a seeded payment cannot make an inexact sum look exact.
        // Through SQL rather than PaymentDao.delete: delete is an operator action that asks the
        // signed-in role for PAYMENT_VOID first, so a fixture that called it would fail on who
        // happens to be signed in when the class boots, not on the rule under test. The cleanup
        // prepares a database; it is not the desk deleting receipts.
        try (Connection connection = DatabaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement("DELETE FROM payments")) {
            statement.executeUpdate();
        }
        PaymentDao payments = new PaymentDao();
        Membership agreement = new MembershipDao().insert(new Membership(0, firstCustomerId(),
                PlanType.YEARLY, new BigDecimal("30600.00"), LocalDate.now().toString(),
                LocalDate.now().plusYears(1).toString(), MembershipStatus.ACTIVE, 0));
        for (String amount : AMOUNTS) {
            payments.insert(new Payment(0, agreement.getCustomerId(), agreement.getId(), null, null,
                    new BigDecimal(amount), PaymentMethod.CASH, LocalDate.now().toString(),
                    "KPI-" + System.nanoTime(), false));
        }
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    private static int firstCustomerId() throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(!customers.isEmpty(), "seeded customers expected");
        return customers.get(0).getId();
    }

    @Test
    void theDashboardsRevenueTotalIsExact() throws Exception {
        List<Payment> payments = new PaymentDao().findAll();
        assertEquals(AMOUNTS.length, payments.size(), "the fixture is the whole table");

        DashboardController.Revenue revenue =
                DashboardController.revenue(payments, LocalDate.now(), 14);
        BigDecimal exact = new BigDecimal("30600.00");

        // The same rows added the way the dashboard used to add them, so the fixture is shown to
        // be one the old code got wrong.
        double asDouble = 0;
        for (Payment payment : payments) {
            asDouble += payment.getAmount().doubleValue();
        }
        System.out.println("KPI total: exact=" + exact.toPlainString()
                + " | added as double=" + asDouble);
        assertNotEquals(0, exact.compareTo(BigDecimal.valueOf(asDouble)),
                "the fixture has to drift in double, or this test proves nothing");

        assertEquals(0, exact.compareTo(revenue.today()), "today's revenue is the ledger's total");
        assertEquals(AMOUNTS.length, revenue.paymentsToday(), "every payment is counted");
        assertEquals(0, exact.compareTo(revenue.trend()[13]), "the trend's last point is today");
        assertEquals("EGP 30,600.00", Money.format(revenue.today()),
                "the card reads the exact total");
    }

    @Test
    void thePlansScreensAveragePriceIsExact() throws Exception {
        List<BigDecimal> prices = new ArrayList<>();
        for (String amount : AMOUNTS) {
            prices.add(new BigDecimal(amount));
        }
        BigDecimal average = Money.average(prices);
        double asDouble = 0;
        for (String amount : AMOUNTS) {
            asDouble += Double.parseDouble(amount);
        }
        System.out.println("Average plan price: exact=" + average.toPlainString()
                + " | added as double=" + (asDouble / AMOUNTS.length));
        assertEquals(new BigDecimal("1457.14"), average, "the mean is rounded once, here");
    }

    @Test
    void moneySumsSkipNothingAndStartAtZero() {
        assertEquals(0, BigDecimal.ZERO.compareTo(Money.sum(List.of())));
        assertEquals(0, new BigDecimal("0.30")
                .compareTo(Money.sum(List.of(new BigDecimal("0.10"), new BigDecimal("0.20")))));
        assertEquals(0, BigDecimal.ZERO.compareTo(Money.average(List.of())));
    }
}
