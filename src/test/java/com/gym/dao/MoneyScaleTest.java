package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.InvalidFieldException;
import com.gym.model.Customer;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.SubscriptionStatus;
import com.gym.model.TrainerSubscription;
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
 * Money is stored with at most two decimals everywhere, not only on payments.
 *
 * Before this test, PaymentDao refused an amount with three decimals while MembershipDao,
 * SessionDao and TrainerSubscriptionDao accepted a price or rate with three. A membership sold at
 * EGP 199.995 could then never be paid off: the last 0.005 is a payment PaymentDao always refuses,
 * so rule 6's outstanding balance never reaches zero and the membership never counts as paid.
 *
 * The price setters now refuse the third decimal at assignment, so the cases below assert the
 * model's refusal. Each DAO keeps its own guard for any value that arrives another way.
 */
class MoneyScaleTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-money-scale-test");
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

    private static List<Customer> customers() throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(!customers.isEmpty(), "seeded customers expected");
        return customers;
    }

    private static Membership membership(int customerId, String price) {
        String start = LocalDate.now().toString();
        return new Membership(0, customerId, PlanType.MONTHLY, new BigDecimal(price),
                start, LocalDate.now().plusMonths(1).toString(), MembershipStatus.ACTIVE, 0);
    }

    @Test
    void aMembershipPriceWithThreeDecimalsIsRefused() throws Exception {
        int customerId = customers().get(0).getId();
        InvalidFieldException refused = assertThrows(InvalidFieldException.class,
                () -> membership(customerId, "199.995"));
        assertTrue(refused.getMessage().contains("2 decimal places"), refused.getMessage());

        // Two decimals, and a trailing zero beyond them, are both fine.
        new MembershipDao().insert(membership(customers().get(1).getId(), "199.99"));
        new MembershipDao().insert(membership(customers().get(2).getId(), "199.990"));
    }

    @Test
    void aSessionPriceWithThreeDecimalsIsRefused() throws Exception {
        Customer customer = customers().get(0);
        InvalidFieldException refused = assertThrows(InvalidFieldException.class,
                () -> new Session(0, customer.getId(), customer.getTrainerId(),
                        LocalDate.now().plusDays(2).toString(), "11:00", 60, SessionStatus.REQUESTED,
                        null, null, new BigDecimal("12.345"), null, null));
        assertTrue(refused.getMessage().contains("2 decimal places"), refused.getMessage());
    }

    @Test
    void aSubscriptionRateWithThreeDecimalsIsRefused() throws Exception {
        Customer customer = customers().get(0);
        assertTrue(customer.getTrainerId() != null, "the seeded customer should have an assigned trainer");
        String start = LocalDate.now().toString();
        InvalidFieldException refused = assertThrows(InvalidFieldException.class,
                () -> new TrainerSubscription(0, customer.getId(), customer.getTrainerId(), start,
                        LocalDate.now().plusMonths(1).toString(), new BigDecimal("250.999"),
                        SubscriptionStatus.ACTIVE));
        assertTrue(refused.getMessage().contains("2 decimal places"), refused.getMessage());
    }

    @Test
    void aWholeAmountIsStillAccepted() throws Exception {
        int customerId = customers().get(3).getId();
        Membership saved = new MembershipDao().insert(membership(customerId, "300"));
        assertEquals(0, new BigDecimal("300").compareTo(saved.getPrice()));
    }
}
