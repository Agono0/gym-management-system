package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.Customer;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.Trainer;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A session that has already happened closes itself.
 *
 * A confirmed session used to stay CONFIRMED forever: the roster, the trainer's day and the
 * dashboard kept showing a session that ended hours ago, and somebody had to click Complete on a
 * session everybody had already left. The sweep completes a CONFIRMED session once its start time
 * plus its duration is behind us, and touches nothing else - a REQUESTED session was never
 * confirmed, a CANCELLED one was called off and a NO_SHOW one is already recorded as a miss, so
 * all three keep their status.
 */
class SessionAutoCompleteTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-session-auto-complete-test");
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

    private static Session book(String day, String time, SessionStatus status) throws Exception {
        Customer customer = new CustomerDao().findAll().get(0);
        Trainer trainer = new TrainerDao().findAll().get(0);
        return new SessionDao().insert(new Session(0, customer.getId(), trainer.getId(), day, time,
                60, status, null, null, null, null, null));
    }

    @Test
    void aConfirmedSessionThatHasEndedIsCompletedAndTheOthersAreLeftAlone() throws Exception {
        String today = LocalDate.now().toString();
        Session ended = book(today, "06:00", SessionStatus.CONFIRMED);
        Session cancelled = book(today, "07:00", SessionStatus.CANCELLED);
        Session noShow = book(today, "08:00", SessionStatus.NO_SHOW);
        Session requested = book(today, "09:00", SessionStatus.REQUESTED);
        Session stillRunning = book(today, "23:00", SessionStatus.CONFIRMED);

        SessionDao sessions = new SessionDao();
        sessions.completeSessionsThatHaveEnded(LocalDate.now().atTime(12, 0));

        assertEquals(SessionStatus.COMPLETED, sessions.findById(ended.getId()).getStatus(),
                "a confirmed session that ended at 07:00 is over by noon");
        assertEquals(SessionStatus.CANCELLED, sessions.findById(cancelled.getId()).getStatus(),
                "a cancelled session is not quietly completed");
        assertEquals(SessionStatus.NO_SHOW, sessions.findById(noShow.getId()).getStatus(),
                "a recorded no-show is not overwritten by the sweep");
        assertEquals(SessionStatus.REQUESTED, sessions.findById(requested.getId()).getStatus(),
                "only a confirmed session may become completed");
        assertEquals(SessionStatus.CONFIRMED, sessions.findById(stillRunning.getId()).getStatus(),
                "a session that has not started yet is still confirmed");
    }

    @Test
    void openingAScreenCompletesTheSessionsThatWereLeftOpen() throws Exception {
        String today = LocalDate.now().toString();
        Session leftOpen = book(today, "00:05", SessionStatus.CONFIRMED);

        Data.ensureReady();

        assertEquals(SessionStatus.COMPLETED, new SessionDao().findById(leftOpen.getId()).getStatus(),
                "every screen load sweeps, so a session left open resolves without a click");
    }

    @Test
    void theSweepIsIdempotent() throws Exception {
        String today = LocalDate.now().toString();
        Session ended = book(today, "10:00", SessionStatus.CONFIRMED);
        SessionDao sessions = new SessionDao();

        sessions.completeSessionsThatHaveEnded(LocalDate.now().atTime(12, 0));
        assertEquals(SessionStatus.COMPLETED, sessions.findById(ended.getId()).getStatus());
        int secondPass = sessions.completeSessionsThatHaveEnded(LocalDate.now().atTime(12, 0));

        assertEquals(0, secondPass, "a session already completed is not completed again");
        assertEquals(SessionStatus.COMPLETED, sessions.findById(ended.getId()).getStatus());
    }
}
