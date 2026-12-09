package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.ValidationException;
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
 * Rule 20: a coach takes one session at a time. An ad-hoc session (one with no published slot)
 * that overlaps another session holding the same coach is refused, and the refusal names the
 * session that blocks it; a non-overlapping ad-hoc session still saves. The check lives in
 * {@code SessionDao.validate}, so the screens and the console print the same verdict.
 *
 * <p>Before this rule only published slots were capacity-checked, so two ad-hoc sessions at the
 * same time for the same coach were accepted.</p>
 */
class AdHocSessionOverlapTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-ad-hoc-overlap-test");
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

    private static List<Trainer> trainers() throws Exception {
        List<Trainer> trainers = new TrainerDao().findAll();
        assertTrue(trainers.size() > 1, "seeded trainers expected");
        return trainers;
    }

    private static int customerAt(int index) throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(customers.size() > index, "seeded customers expected");
        return customers.get(index).getId();
    }

    private static Session adHoc(SessionDao dao, int customerId, int trainerId, String day,
                                 String startTime, int durationMin, SessionStatus status)
            throws Exception {
        return dao.insert(new Session(0, customerId, trainerId, day, startTime, durationMin, status,
                null, null, new BigDecimal("40.00"), null, "ad-hoc session"));
    }

    @Test
    void anAdHocSessionThatOverlapsAnotherForTheSameCoachIsRefused() throws Exception {
        SessionDao dao = new SessionDao();
        int trainerId = trainers().get(0).getId();
        String day = LocalDate.now().plusDays(150).toString();

        Session held = adHoc(dao, customerAt(0), trainerId, day, "10:00", 60, SessionStatus.CONFIRMED);

        ValidationException refused = assertThrows(ValidationException.class,
                () -> adHoc(dao, customerAt(1), trainerId, day, "10:30", 60, SessionStatus.CONFIRMED));

        assertTrue(refused.getMessage().contains("is already booked at that time"), refused.getMessage());
        assertTrue(refused.getMessage().contains("Session #" + held.getId()),
                "the refusal names the session that blocks it: " + refused.getMessage());
    }

    @Test
    void aNonOverlappingAdHocSessionStillSaves() throws Exception {
        SessionDao dao = new SessionDao();
        int trainerId = trainers().get(0).getId();
        int otherTrainerId = trainers().get(1).getId();
        String day = LocalDate.now().plusDays(151).toString();

        adHoc(dao, customerAt(0), trainerId, day, "10:00", 60, SessionStatus.CONFIRMED);

        Session later = assertDoesNotThrow(
                () -> adHoc(dao, customerAt(1), trainerId, day, "11:00", 60, SessionStatus.CONFIRMED));
        assertTrue(later.getId() > 0, "an ad-hoc session right after the first one must save");

        Session otherCoach = assertDoesNotThrow(
                () -> adHoc(dao, customerAt(1), otherTrainerId, day, "10:00", 60, SessionStatus.CONFIRMED));
        assertTrue(otherCoach.getId() > 0, "another coach is free at the same time");
    }

    @Test
    void aRequestedSessionOnlyHoldsTheCoachOnceItIsConfirmed() throws Exception {
        SessionDao dao = new SessionDao();
        int trainerId = trainers().get(0).getId();
        String day = LocalDate.now().plusDays(152).toString();

        Session first = adHoc(dao, customerAt(0), trainerId, day, "10:00", 60, SessionStatus.REQUESTED);
        Session second = assertDoesNotThrow(
                () -> adHoc(dao, customerAt(1), trainerId, day, "10:00", 60, SessionStatus.REQUESTED),
                "two members may ask for the same hour; nothing is reserved yet");

        first.setStatus(SessionStatus.CONFIRMED);
        assertDoesNotThrow(() -> dao.update(first));

        second.setStatus(SessionStatus.CONFIRMED);
        ValidationException refused = assertThrows(ValidationException.class, () -> dao.update(second));
        assertTrue(refused.getMessage().contains("Session #" + first.getId()),
                "confirming the second ask is refused and names the confirmed session: "
                        + refused.getMessage());
    }
}
