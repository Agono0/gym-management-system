package com.gym.dao;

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

class AttendanceFutureDateTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-attendance-future-test");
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
    void aCheckInDatedTomorrowIsRefusedAtTheTurnstile() throws Exception {
        int customerId = activeCustomerId();
        String tomorrow = LocalDate.now().plusDays(1).toString();

        ValidationException refusal = assertThrows(ValidationException.class,
                () -> new AttendanceDao().recordCheckIn(customerId, tomorrow, "08:00"));

        assertTrue(refusal.getMessage().contains("future"), refusal.getMessage());
    }

    @Test
    void aRowDatedAfterTodayCannotBeInserted() throws Exception {
        int customerId = activeCustomerId();
        String later = LocalDate.now().plusDays(2).toString();

        assertThrows(ValidationException.class,
                () -> new AttendanceDao().insert(new Attendance(0, customerId, later, "08:00",
                        null)));
    }

    @Test
    void anEarlierDayIsStillAccepted() throws Exception {
        int customerId = activeCustomerId();
        String earlier = LocalDate.now().minusDays(60).toString();

        Attendance saved = new AttendanceDao().insert(
                new Attendance(0, customerId, earlier, "08:00", "09:00"));

        assertTrue(saved.getId() > 0, "a past visit is still a valid record");
    }
}
