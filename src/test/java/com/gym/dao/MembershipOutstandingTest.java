package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.Customer;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Payment;
import com.gym.model.PaymentMethod;
import com.gym.model.PlanType;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Rule 6's balance is answered in one place, in {@code BigDecimal}.
 *
 * The membership inspector used to add the payments up itself, in {@code double}, over every
 * payment in the database. This pins the read it now asks for: the price minus the live payments,
 * floored at zero, with a voided payment counting for nothing and a cancelled agreement owing
 * nothing - the same reading {@code PaymentDao.requireWithinRemaining} enforces on the write side.
 */
class MembershipOutstandingTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-membership-outstanding-test");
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

    @Test
    void theBalanceFollowsTheLivePaymentsAndTheAgreementStatus() throws Exception {
        Customer customer = new CustomerDao().findAll().get(0);
        String start = LocalDate.now().toString();
        String end = LocalDate.now().plusDays(30).toString();
        Membership membership = new MembershipDao().insert(new Membership(0, customer.getId(),
                PlanType.MONTHLY, new BigDecimal("100.00"), start, end, MembershipStatus.ACTIVE, 0));
        PaymentDao payments = new PaymentDao();

        assertBalance("100.00", payments, membership, "nothing paid yet");

        Payment part = payments.insert(new Payment(0, customer.getId(), membership.getId(),
                null, null, new BigDecimal("40.00"), PaymentMethod.CASH, start,
                "REC-AUDIT-OUT-1", false));
        assertBalance("60.00", payments, membership, "a live payment reduces the balance");

        part.setVoided(true);
        part.setVoidReason("keyed twice");
        part.setVoidedDate(start);
        payments.update(part);
        assertBalance("100.00", payments, membership, "a voided payment is history, not money");

        payments.insert(new Payment(0, customer.getId(), membership.getId(),
                null, null, new BigDecimal("100.00"), PaymentMethod.CARD, start,
                "REC-AUDIT-OUT-2", false));
        assertBalance("0.00", payments, membership, "a paid-off agreement owes nothing");

        membership.setStatus(MembershipStatus.CANCELLED);
        new MembershipDao().update(membership);
        assertBalance("0.00", payments, membership, "a cancelled agreement owes nothing");
    }

    private static void assertBalance(String expected, PaymentDao payments,
                                      Membership membership, String why) throws Exception {
        assertEquals(0, new BigDecimal(expected)
                        .compareTo(payments.outstandingForMembership(membership.getId())),
                "rule 6 balance: " + why);
    }
}
