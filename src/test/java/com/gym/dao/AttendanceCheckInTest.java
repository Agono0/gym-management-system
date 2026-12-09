package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.ValidationException;
import com.gym.model.Attendance;
import com.gym.model.Customer;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Rule 5's same-day re-check-in, in one place.
 *
 * The GUI and the CLI each wrote their own version and disagreed: both overwrote the first
 * check-in time of the day, and only the GUI cleared a recorded check-out. So the morning arrival
 * time was destroyed by the evening re-entry, and the two entry points stored different rows for
 * the same sequence of events.
 */
class AttendanceCheckInTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-attendance-checkin-test");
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

    private static int activeCustomerId() throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(!customers.isEmpty(), "seeded customers expected");
        return customers.get(0).getId();
    }

    @Test
    void theFirstCheckInOfTheDayInsertsARow() throws Exception {
        AttendanceDao dao = new AttendanceDao();
        String day = LocalDate.now().minusDays(40).toString();
        Attendance row = dao.recordCheckIn(activeCustomerId(), day, "08:00");

        assertNotNull(dao.findById(row.getId()));
        assertEquals("08:00", dao.findById(row.getId()).getCheckIn());
    }

    @Test
    void aSecondCheckInKeepsTheFirstArrivalTimeAndClearsTheCheckOut() throws Exception {
        AttendanceDao dao = new AttendanceDao();
        int customerId = activeCustomerId();
        String day = LocalDate.now().minusDays(41).toString();

        Attendance morning = dao.recordCheckIn(customerId, day, "07:30");
        // They leave at noon, then come back in the evening.
        Attendance left = dao.findById(morning.getId());
        left.setCheckOut("12:00");
        dao.update(left);

        Attendance evening = dao.recordCheckIn(customerId, day, "18:15");

        assertEquals(morning.getId(), evening.getId(), "a re-check-in must reuse the same row");
        assertEquals("07:30", evening.getCheckIn(), "the first arrival time is the record, it must survive");
        assertNull(evening.getCheckOut(), "the member is inside again, so the check-out is cleared");
    }

    @Test
    void aCheckInOnAnotherDayStartsANewRow() throws Exception {
        AttendanceDao dao = new AttendanceDao();
        int customerId = activeCustomerId();
        Attendance first = dao.recordCheckIn(customerId, LocalDate.now().minusDays(42).toString(), "08:00");
        Attendance second = dao.recordCheckIn(customerId, LocalDate.now().minusDays(43).toString(), "08:00");

        assertTrue(first.getId() != second.getId(), "a different day is a different visit");
    }

    @Test
    void aBadTimeIsRefusedRatherThanStored() throws Exception {
        AttendanceDao dao = new AttendanceDao();
        int customerId = activeCustomerId();
        String day = LocalDate.now().minusDays(44).toString();

        assertThrows(ValidationException.class, () -> dao.recordCheckIn(customerId, day, "8am"));
        assertThrows(ValidationException.class, () -> dao.recordCheckIn(customerId, day, "08:00:00"));
        assertThrows(ValidationException.class, () -> dao.recordCheckIn(customerId, "2026-02-31", "08:00"));
    }
}
