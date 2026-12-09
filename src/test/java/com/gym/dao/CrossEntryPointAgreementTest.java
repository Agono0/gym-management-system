package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.cli.GymRulesHelper;
import com.gym.exception.ValidationException;
import com.gym.model.Attendance;
import com.gym.model.AvailabilityStatus;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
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
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * These tests protect agreements, they do not fix anything.
 *
 * The CLI helper and the JavaFX path each carry their own copy of several rules, and the DAO now
 * carries a third. Where the copies agree today they agree because two people wrote the same
 * expression, not because anything checks it: the next edit to either side can make them diverge
 * silently, and that is exactly how rule 5's re-check-in came to destroy a member's arrival time.
 *
 * So each case below runs the same input through both entry points and asserts the same answer.
 * They pass on the day they were written. Their value is that tomorrow's edit fails here instead of
 * diverging in front of a user.
 *
 * Scope note: the JavaFX copies live inside controllers that need a display, so the entry points
 * compared here are the CLI helper and the DAO. The GUI's capacity and cancellation expressions are
 * the same ones written out below; a display-backed test for them belongs to the controller lane.
 */
class CrossEntryPointAgreementTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-cross-entry-test");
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

    private static int customerAt(int index) throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(customers.size() > index, "seeded customers expected");
        return customers.get(index).getId();
    }

    private static int firstTrainerId() throws Exception {
        List<Trainer> trainers = new TrainerDao().findAll();
        assertTrue(!trainers.isEmpty(), "seeded trainers expected");
        return trainers.get(0).getId();
    }

    private static TrainerAvailability slot(int dayOffset, int maxCustomers) throws Exception {
        return new TrainerAvailabilityDao().insert(new TrainerAvailability(0, firstTrainerId(),
                LocalDate.now().plusDays(dayOffset).toString(), "09:00", "10:00", maxCustomers,
                AvailabilityStatus.OPEN));
    }

    /**
     * Rule 17 at the boundary: a slot with one place takes exactly one booking, and the second
     * attempt is refused by both entry points with the same verdict.
     */
    @Test
    void capacityRefusesTheBookingAfterTheLastPlaceThroughBothEntryPoints() throws Exception {
        GymRulesHelper cli = new GymRulesHelper();
        SessionDao dao = new SessionDao();
        TrainerAvailability slot = slot(60, 1);

        // One place: the first booking is accepted by both.
        Session viaCli = cli.bookOpenSlot(customerAt(0), slot.getId(), 60, null, BigDecimal.ZERO, "cli");
        assertEquals(SessionStatus.CONFIRMED, viaCli.getStatus());

        // The slot is now full. The CLI refuses, and so does the DAO for the same input.
        assertThrows(ValidationException.class,
                () -> cli.bookOpenSlot(customerAt(1), slot.getId(), 60, null, BigDecimal.ZERO, "cli"));
        ValidationException viaDao = assertThrows(ValidationException.class,
                () -> dao.insert(new Session(0, customerAt(1), slot.getTrainerId(), slot.getDate(),
                        slot.getStartTime(), 60, SessionStatus.CONFIRMED, slot.getId(), null,
                        BigDecimal.ZERO, null, "dao")));
        assertTrue(viaDao.getMessage().contains("Slot #" + slot.getId() + " is full"),
                viaDao.getMessage());
    }

    /** Rule 17 one place below the cap: both entry points accept. */
    @Test
    void capacityAcceptsTheBookingThatStillFitsThroughBothEntryPoints() throws Exception {
        GymRulesHelper cli = new GymRulesHelper();
        SessionDao dao = new SessionDao();
        TrainerAvailability slot = slot(61, 2);

        cli.bookOpenSlot(customerAt(0), slot.getId(), 60, null, BigDecimal.ZERO, "cli");
        dao.insert(new Session(0, customerAt(1), slot.getTrainerId(), slot.getDate(),
                slot.getStartTime(), 60, SessionStatus.CONFIRMED, slot.getId(), null,
                BigDecimal.ZERO, null, "dao"));

        int inSlot = 0;
        for (Session booked : new SessionDao().findByTrainerId(slot.getTrainerId())) {
            if (booked.getAvailabilityId() != null && booked.getAvailabilityId().intValue() == slot.getId()) {
                inSlot++;
            }
        }
        assertEquals(2, inSlot, "two bookings should fit in a slot of two");
    }

    /**
     * Rule 10's verdict: the CLI reports the cancellation as free or late, and the DAO's method must
     * agree for the same session. The CLI reads the system clock, so these use a wide margin rather
     * than the exact boundary; the boundary itself is pinned in SessionCancellationNoticeTest,
     * which can pass the clock in.
     */
    @Test
    void theCancellationVerdictAgreesThroughBothEntryPoints() throws Exception {
        GymRulesHelper cli = new GymRulesHelper();
        SessionDao dao = new SessionDao();

        // Three hours ahead: both call it free.
        LocalDateTime farStart = LocalDateTime.now().plusHours(3).withSecond(0).withNano(0);
        Session far = new SessionDao().insert(new Session(0, customerAt(0), firstTrainerId(),
                farStart.toLocalDate().toString(), farStart.toLocalTime().toString(),
                60, SessionStatus.CONFIRMED, null, null, BigDecimal.ZERO, null, "far"));
        assertTrue(cli.cancelSession(far.getId(), "test").toLowerCase().contains("free"));
        assertTrue(dao.isFreeCancellation(dao.findById(far.getId()), LocalDateTime.now()));

        // Thirty minutes ahead: both call it late.
        LocalDateTime soonStart = LocalDateTime.now().plusMinutes(30).withSecond(0).withNano(0);
        Session soon = new SessionDao().insert(new Session(0, customerAt(1), firstTrainerId(),
                soonStart.toLocalDate().toString(), soonStart.toLocalTime().toString(),
                60, SessionStatus.CONFIRMED, null, null, BigDecimal.ZERO, null, "soon"));
        assertTrue(cli.cancelSession(soon.getId(), "test").toLowerCase().contains("late"));
        assertTrue(!dao.isFreeCancellation(dao.findById(soon.getId()), LocalDateTime.now()));
    }

    /**
     * Rule 9's time shape: a check-in time with seconds is refused by the CLI path and by the DAO's
     * own method, so neither can store a shape the other would reject.
     */
    @Test
    void aTimeWithSecondsIsRefusedThroughBothEntryPoints() throws Exception {
        GymRulesHelper cli = new GymRulesHelper();
        AttendanceDao dao = new AttendanceDao();
        String day = LocalDate.now().minusDays(70).toString();

        assertThrows(ValidationException.class, () -> cli.checkIn(customerAt(0), day, "08:00:00"));
        assertThrows(ValidationException.class, () -> dao.recordCheckIn(customerAt(0), day, "08:00:00"));

        // And the plain shape is accepted by both, on separate days so they do not share a row.
        Attendance viaDao = dao.recordCheckIn(customerAt(0), day, "08:00");
        assertEquals("08:00", viaDao.getCheckIn());
        Attendance viaCli = cli.checkIn(customerAt(0), LocalDate.now().minusDays(71).toString(), "08:15");
        assertEquals("08:15", viaCli.getCheckIn());
    }

    /**
     * A member this test owns, with an ACTIVE agreement, so the assertions do not depend on the
     * seeded roster's dates or on which days it already has attendance rows for.
     */
    private static int freshActiveMember(String name, String phone) throws Exception {
        Customer customer = new CustomerDao().insert(new Customer(0, name, phone, "", "", "",
                "", "Next of kin", "01000000199", CustomerStatus.ACTIVE,
                LocalDate.now().toString(), null));
        new MembershipDao().insert(new Membership(0, customer.getId(), PlanType.MONTHLY,
                new BigDecimal("60.00"), LocalDate.now().minusDays(1).toString(),
                LocalDate.now().plusDays(30).toString(), MembershipStatus.ACTIVE, 0));
        return customer.getId();
    }

    /**
     * Rule 5's same-day re-check-in through the CLI path has to land on the DAO's answer: the row
     * is reused, the first arrival time survives, and a recorded check-out is cleared because the
     * member is inside again. The CLI used to write its own version, which overwrote the arrival
     * time and left the check-out in place.
     */
    @Test
    void aSameDayReCheckInThroughTheCliKeepsTheFirstArrivalTime() throws Exception {
        GymRulesHelper cli = new GymRulesHelper();
        AttendanceDao dao = new AttendanceDao();
        int customerId = freshActiveMember("Re-entry Member", "01000000101");
        String day = LocalDate.now().toString();

        Attendance morning = dao.recordCheckIn(customerId, day, "07:30");
        Attendance left = dao.findById(morning.getId());
        left.setCheckOut("12:00");
        dao.update(left);

        Attendance evening = cli.checkIn(customerId, day, "18:15");

        assertEquals(morning.getId(), evening.getId(), "a re-check-in must reuse the same row");
        assertEquals("07:30", evening.getCheckIn(), "the first arrival time is the record");
        assertNull(evening.getCheckOut(), "the member is inside again, so the check-out is cleared");
    }

    /**
     * A second check-out must not move the recorded departure time of a visit that already ended.
     * The CLI used to take the day's row and overwrite its check-out whatever it held.
     */
    @Test
    void aSecondCheckOutIsRefusedInsteadOfMovingTheDepartureTime() throws Exception {
        GymRulesHelper cli = new GymRulesHelper();
        AttendanceDao dao = new AttendanceDao();
        int customerId = freshActiveMember("Check-out Member", "01000000102");
        String day = LocalDate.now().toString();

        dao.recordCheckIn(customerId, day, "07:00");
        cli.checkOut(customerId, day, "12:00");
        assertThrows(ValidationException.class, () -> cli.checkOut(customerId, day, "18:00"));

        boolean seen = false;
        for (Attendance row : dao.findByCustomerId(customerId)) {
            if (day.equals(row.getDate())) {
                seen = true;
                assertEquals("12:00", row.getCheckOut(),
                        "the first recorded departure is the visit's end");
            }
        }
        assertTrue(seen, "the day's row must still exist");
    }
}
