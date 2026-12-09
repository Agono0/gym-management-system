package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.ui.Data;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MemberDoubleBookingTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-member-double-booking-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
    }

    @BeforeEach
    void signIn() {
        SessionContext.signedIn("double-booking-test", StaffRole.ADMIN);
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    private static List<Customer> customers() throws Exception {
        List<Customer> all = new CustomerDao().findAll();
        assertTrue(all.size() >= 2, "two seeded members expected");
        return all;
    }

    private static List<Trainer> trainers() throws Exception {
        List<Trainer> all = new TrainerDao().findAll();
        assertTrue(all.size() >= 2, "two seeded coaches expected");
        return all;
    }

    private static Session book(int customerId, int trainerId, LocalDate day, String time,
                                SessionStatus status) throws Exception {
        return new SessionDao().insert(new Session(0, customerId, trainerId, day.toString(),
                time, 60, status, null, null, new BigDecimal("200.00"), null, null));
    }

    @Test
    void aMemberCannotBeBookedWithTwoCoachesAtTheSameTime() throws Exception {
        List<Customer> members = customers();
        List<Trainer> coaches = trainers();
        int member = members.get(0).getId();
        int firstCoach = coaches.get(0).getId();
        int secondCoach = coaches.get(1).getId();
        LocalDate day = LocalDate.now().plusDays(40);

        book(member, firstCoach, day, "09:00", SessionStatus.CONFIRMED);

        ValidationException refusal = assertThrows(ValidationException.class,
                () -> book(member, secondCoach, day, "09:30", SessionStatus.CONFIRMED),
                "the same member on two coaches books at one time must be refused");
        assertFalse(refusal.getMessage().contains("Rule"),
                "the refusal says the problem, not a rule number: " + refusal.getMessage());
        assertTrue(refusal.getMessage().contains(coaches.get(0).getFullName().trim()),
                "the refusal names the coach the member is already with: " + refusal.getMessage());
    }

    @Test
    void aMemberCanBeBookedWithTwoCoachesAtDifferentTimes() throws Exception {
        List<Customer> members = customers();
        List<Trainer> coaches = trainers();
        int member = members.get(1).getId();
        LocalDate day = LocalDate.now().plusDays(41);

        book(member, coaches.get(0).getId(), day, "09:00", SessionStatus.CONFIRMED);
        assertDoesNotThrow(() -> book(member, coaches.get(1).getId(), day, "11:00",
                SessionStatus.CONFIRMED), "two sessions hours apart are not a clash");
    }

    @Test
    void aCancelledSessionDoesNotHoldTheMembersTime() throws Exception {
        List<Customer> members = customers();
        List<Trainer> coaches = trainers();
        int member = members.get(0).getId();
        LocalDate day = LocalDate.now().plusDays(42);

        book(member, coaches.get(0).getId(), day, "09:00", SessionStatus.CANCELLED);
        assertDoesNotThrow(() -> book(member, coaches.get(1).getId(), day, "09:30",
                SessionStatus.CONFIRMED), "a cancelled session gives the hour back");
    }

    @Test
    void aClashAcrossMidnightIsRefused() throws Exception {
        List<Customer> members = customers();
        List<Trainer> coaches = trainers();
        int member = members.get(0).getId();
        LocalDate day = LocalDate.now().plusDays(43);

        book(member, coaches.get(0).getId(), day, "23:30", SessionStatus.CONFIRMED);

        ValidationException refusal = assertThrows(ValidationException.class,
                () -> book(member, coaches.get(1).getId(), day.plusDays(1), "00:15",
                        SessionStatus.CONFIRMED),
                "a 23:30 session and a 00:15 one are the same clash on two dates");
        assertTrue(refusal.getMessage().contains(coaches.get(0).getFullName().trim()),
                "the refusal names the coach across midnight too: " + refusal.getMessage());
    }

    @Test
    void aMemberCannotTakeTwoSeatsInOnePublishedSlot() throws Exception {
        List<Customer> members = customers();
        List<Trainer> coaches = trainers();
        int member = members.get(0).getId();
        LocalDate day = LocalDate.now().plusDays(44);
        int slotId = new TrainerAvailabilityDao().insert(new TrainerAvailability(0,
                coaches.get(0).getId(), day.toString(), "18:00", "19:00", 2, null))
                .getId();

        new SessionDao().insert(new Session(0, member, coaches.get(0).getId(), day.toString(),
                "18:00", 60, SessionStatus.CONFIRMED, slotId, null, new BigDecimal("200.00"),
                null, null));

        ValidationException refusal = assertThrows(ValidationException.class,
                () -> new SessionDao().insert(new Session(0, member, coaches.get(0).getId(),
                        day.toString(), "18:00", 60, SessionStatus.CONFIRMED, slotId, null,
                        new BigDecimal("200.00"), null, null)),
                "one member must not take two seats of the same slot");
        assertTrue(refusal.getMessage().contains(coaches.get(0).getFullName().trim()),
                "the refusal names the coach: " + refusal.getMessage());
    }
}
