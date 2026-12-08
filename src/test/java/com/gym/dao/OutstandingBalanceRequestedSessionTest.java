package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.cli.GymRulesHelper;
import com.gym.model.Customer;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.Trainer;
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
 * Rule 6 counts a session's price as owed only once the session is a sale.
 *
 * <p>{@code PaymentDao.requireWithinRemaining} refuses to take money for a {@code REQUESTED}
 * session ("confirm it before taking payment"), but the outstanding balance counted that price
 * anyway. So the register told the cashier the member owed an amount it would then refuse to
 * collect, and the payment screen offered that session as the oldest unpaid item of its type.
 *
 * <p>A confirmed ad-hoc session is the opposite case and must stay in the total: the price is owed
 * from the moment the session is booked, and the balance has to clear when it is paid.
 */
class OutstandingBalanceRequestedSessionTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-outstanding-requested-test");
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

    private static int customerId() throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(!customers.isEmpty(), "seeded customers expected");
        return customers.get(0).getId();
    }

    private static int trainerId() throws Exception {
        List<Trainer> trainers = new TrainerDao().findAll();
        assertTrue(!trainers.isEmpty(), "seeded trainers expected");
        return trainers.get(0).getId();
    }

    @Test
    void aRequestedSessionIsNotOwedUntilItIsConfirmed() throws Exception {
        GymRulesHelper cli = new GymRulesHelper();
        SessionDao dao = new SessionDao();
        int customerId = customerId();
        BigDecimal price = new BigDecimal("45.00");

        BigDecimal before = cli.computeOutstandingBalance(customerId);

        Session requested = dao.insert(new Session(0, customerId, trainerId(),
                LocalDate.now().plusDays(80).toString(), "09:00", 60, SessionStatus.REQUESTED,
                null, null, price, null, "requested outside published slots"));

        assertEquals(0, before.compareTo(cli.computeOutstandingBalance(customerId)),
                "a REQUESTED session is not sold yet, so rule 6 must not count its price");

        requested.setStatus(SessionStatus.CONFIRMED);
        dao.update(requested);

        assertEquals(0, before.add(price).compareTo(cli.computeOutstandingBalance(customerId)),
                "a CONFIRMED ad-hoc session is owed until it is paid");
    }

    @Test
    void payingTheConfirmedSessionClearsItFromTheBalance() throws Exception {
        GymRulesHelper cli = new GymRulesHelper();
        SessionDao sessionDao = new SessionDao();
        int customerId = customerId();
        BigDecimal price = new BigDecimal("30.00");

        Session confirmed = sessionDao.insert(new Session(0, customerId, trainerId(),
                LocalDate.now().plusDays(81).toString(), "10:00", 60, SessionStatus.CONFIRMED,
                null, null, price, null, "ad-hoc session"));
        BigDecimal withSession = cli.computeOutstandingBalance(customerId);

        PaymentDao paymentDao = new PaymentDao();
        paymentDao.insert(com.gym.model.Payment.forSession(customerId, confirmed.getId(), price,
                com.gym.model.PaymentMethod.CASH, LocalDate.now().toString(), "REC-9901"));

        assertEquals(0, withSession.subtract(price).compareTo(cli.computeOutstandingBalance(customerId)),
                "the paid session leaves the balance");
    }
}
