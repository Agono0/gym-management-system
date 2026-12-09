package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Payment;
import com.gym.model.PaymentMethod;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PaymentIntegrityTest {

    private static Path tempDir;
    private static int customerId;
    private static int membershipId;

    @BeforeAll
    static void boot() throws Exception {
        tempDir = Files.createTempDirectory("gym-money-probe");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
        SessionContext.signedIn("probe", StaffRole.ADMIN);
        Customer c = new Customer();
        c.setFullName("Probe Member");
        c.setPhone("01000007777");
        c.setEmergencyName("E");
        c.setEmergencyPhone("01000007777");
        c.setStatus(CustomerStatus.ACTIVE);
        c.setJoinDate(LocalDate.now().toString());
        customerId = new CustomerDao().insert(c).getId();
        membershipId = new MembershipDao().insert(new Membership(0, customerId, PlanType.MONTHLY,
                new BigDecimal("100.00"), LocalDate.now().toString(),
                LocalDate.now().plusDays(30).toString(), MembershipStatus.ACTIVE, 0)).getId();
    }

    @AfterAll
    static void done() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        try (var f = Files.walk(tempDir)) {
            f.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }

    private static Payment pay(String amount, String receipt) {
        return Payment.forMembership(customerId, membershipId, new BigDecimal(amount),
                PaymentMethod.CASH, LocalDate.now().toString(), receipt);
    }

    @Test
    void voidWithoutAReasonOrDateIsRefused() throws Exception {
        PaymentDao dao = new PaymentDao();
        Payment p = dao.insert(pay("10.00", "INTEG-1"));
        p.setVoided(true);
        assertThrows(ValidationException.class, () -> dao.update(p));
        p.setVoidReason("Wrong member");
        assertThrows(ValidationException.class, () -> dao.update(p));
        p.setVoidedDate(LocalDate.now().toString());
        dao.update(p);
        assertTrue(dao.findById(p.getId()).isVoided());
    }

    @Test
    void aPaymentCannotBeBornVoidedOverThePrice() throws Exception {
        Payment p = pay("500.00", "INTEG-2");
        p.setVoided(true);
        p.setVoidReason("Never taken");
        p.setVoidedDate(LocalDate.now().toString());
        ValidationException refused = assertThrows(ValidationException.class,
                () -> new PaymentDao().insert(p));
        assertTrue(refused.getMessage().contains("remaining"), refused.getMessage());
        assertNull(new PaymentDao().findByReceiptNo("INTEG-2"));
    }

    @Test
    void aPaymentIsNeverHardDeleted() throws Exception {
        PaymentDao dao = new PaymentDao();
        Payment p = dao.insert(pay("5.00", "INTEG-3"));
        ValidationException refused = assertThrows(ValidationException.class,
                () -> dao.delete(p.getId()));
        assertTrue(refused.getMessage().contains("voided and never deleted"), refused.getMessage());
        assertNotNull(dao.findById(p.getId()));
    }

    @Test
    void aPaymentOnACancelledMembershipCanStillBeVoided() throws Exception {
        PaymentDao dao = new PaymentDao();
        Membership own = new MembershipDao().insert(new Membership(0, customerId, PlanType.MONTHLY,
                new BigDecimal("100.00"), LocalDate.now().toString(),
                LocalDate.now().plusDays(30).toString(), MembershipStatus.ACTIVE, 0));
        Payment p = dao.insert(Payment.forMembership(customerId, own.getId(), new BigDecimal("7.00"),
                PaymentMethod.CASH, LocalDate.now().toString(), "INTEG-4"));
        own.setStatus(MembershipStatus.CANCELLED);
        new MembershipDao().update(own);
        p.setVoided(true);
        p.setVoidReason("Cancelled plan");
        p.setVoidedDate(LocalDate.now().toString());
        dao.update(p);
        assertTrue(dao.findById(p.getId()).isVoided());
    }
}
