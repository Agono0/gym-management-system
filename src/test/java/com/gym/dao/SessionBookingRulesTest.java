package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.ValidationException;
import com.gym.model.Attendance;
import com.gym.model.AvailabilityStatus;
import com.gym.model.Customer;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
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
 * Regression tests for three data-layer rules the GUI could break before this test existed:
 * a slot could be booked past maxCustomers because the cap was only checked in the CLI helper
 * (rule 17), times with seconds were accepted and stored next to HH:mm times (rule 9), and a
 * blank check-out was saved as "" so the row looked checked out (rule 5).
 */
class SessionBookingRulesTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-session-booking-test");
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

    private static int firstTrainerId() throws Exception {
        List<Trainer> trainers = new TrainerDao().findAll();
        assertTrue(!trainers.isEmpty(), "seeded trainers expected");
        return trainers.get(0).getId();
    }

    private static int customerAt(int index) throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(customers.size() > index, "seeded customers expected");
        return customers.get(index).getId();
    }

    private static TrainerAvailability newSlot(int trainerId, int maxCustomers, int dayOffset) throws Exception {
        String day = LocalDate.now().plusDays(dayOffset).toString();
        return new TrainerAvailabilityDao().insert(new TrainerAvailability(
                0, trainerId, day, "09:00", "10:00", maxCustomers, AvailabilityStatus.OPEN));
    }

    private static Session confirmed(SessionDao dao, int customerId, int trainerId, TrainerAvailability slot)
            throws Exception {
        return dao.insert(new Session(0, customerId, trainerId, slot.getDate(), slot.getStartTime(),
                60, SessionStatus.CONFIRMED, slot.getId(), null, BigDecimal.ZERO, null, "booked by test"));
    }

    @Test
    void aConfirmedBookingCannotExceedTheSlotCapacity() throws Exception {
        int trainerId = firstTrainerId();
        TrainerAvailability slot = newSlot(trainerId, 1, 3);
        SessionDao dao = new SessionDao();

        confirmed(dao, customerAt(0), trainerId, slot);

        // Rule 17: the slot holds one CONFIRMED session, so a second one is refused.
        ValidationException full = assertThrows(ValidationException.class,
                () -> confirmed(dao, customerAt(1), trainerId, slot));
        assertTrue(full.getMessage().contains("Slot #" + slot.getId() + " is full"),
                "the refusal names the slot that is full: " + full.getMessage());

        // A request for the same slot is still allowed: only CONFIRMED sessions fill capacity.
        dao.insert(new Session(0, customerAt(1), trainerId, slot.getDate(), slot.getStartTime(),
                60, SessionStatus.REQUESTED, slot.getId(), null, BigDecimal.ZERO, null, "requested"));
    }

    @Test
    void cancellingASessionFreesCapacityInItsSlot() throws Exception {
        int trainerId = firstTrainerId();
        TrainerAvailability slot = newSlot(trainerId, 1, 5);
        SessionDao dao = new SessionDao();

        Session first = confirmed(dao, customerAt(0), trainerId, slot);
        first.setStatus(SessionStatus.CANCELLED);
        first.setCancelReason("test cancellation");
        dao.update(first);

        // Rule 17: cancelled sessions no longer count, so the slot has room again.
        confirmed(dao, customerAt(1), trainerId, slot);
    }

    @Test
    void reSavingAConfirmedSessionDoesNotCountItAgainstTheCapacityTwice() throws Exception {
        int trainerId = firstTrainerId();
        TrainerAvailability slot = newSlot(trainerId, 1, 7);
        SessionDao dao = new SessionDao();

        Session booked = confirmed(dao, customerAt(0), trainerId, slot);
        booked.setSessionNotes("edited notes");
        dao.update(booked);

        assertEquals("edited notes", dao.findById(booked.getId()).getSessionNotes());
    }

    @Test
    void timesWithSecondsAreRefusedEverywhere() throws Exception {
        int trainerId = firstTrainerId();
        TrainerAvailability slot = newSlot(trainerId, 2, 9);
        SessionDao sessions = new SessionDao();

        // Rule 9: HH:mm only. "09:00:30" would be stored and then sort beside "09:00".
        ValidationException sessionTime = assertThrows(ValidationException.class,
                () -> sessions.insert(new Session(0, customerAt(0), trainerId, slot.getDate(), "09:00:30",
                        60, SessionStatus.REQUESTED, null, null, BigDecimal.ZERO, null, null)));
        assertTrue(sessionTime.getMessage().contains("HH:mm"), sessionTime.getMessage());

        ValidationException slotTime = assertThrows(ValidationException.class,
                () -> new TrainerAvailabilityDao().insert(new TrainerAvailability(
                        0, trainerId, LocalDate.now().plusDays(11).toString(), "09:00:00", "10:00", 2,
                        AvailabilityStatus.OPEN)));
        assertTrue(slotTime.getMessage().contains("HH:mm"), slotTime.getMessage());

        ValidationException checkInTime = assertThrows(ValidationException.class,
                () -> new AttendanceDao().insert(new Attendance(
                        0, customerAt(0), LocalDate.now().minusDays(35).toString(), "08:00:00", null)));
        assertTrue(checkInTime.getMessage().contains("HH:mm"), checkInTime.getMessage());
    }

    @Test
    void aBlankCheckOutIsStoredAsNullSoTheMemberStillReadsAsInside() throws Exception {
        AttendanceDao dao = new AttendanceDao();
        Attendance saved = dao.insert(new Attendance(
                0, customerAt(0), LocalDate.now().minusDays(36).toString(), "08:00", "   "));

        assertNull(dao.findById(saved.getId()).getCheckOut(),
                "a blank check-out must come back as null, not as an empty string");
    }
}
