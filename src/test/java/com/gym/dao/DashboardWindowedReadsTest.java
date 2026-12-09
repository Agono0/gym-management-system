package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.model.Attendance;
import com.gym.model.Customer;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
import com.gym.model.CustomerStatus;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.ui.Data;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DashboardWindowedReadsTest {

    private static Path tempDir;
    private static int trainerId;
    private static int customerId;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-dashboard-window-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
        SessionContext.signedIn("dashboard reader", StaffRole.ADMIN);
        List<Trainer> trainers = new TrainerDao().findAll();
        trainerId = trainers.isEmpty() ? 1 : trainers.get(0).getId();
        Customer customer = new Customer();
        customer.setFullName("Window Member");
        customer.setPhone("01000009999");
        customer.setEmergencyName("Emergency");
        customer.setEmergencyPhone("01000000000");
        customer.setStatus(CustomerStatus.ACTIVE);
        customer.setJoinDate(LocalDate.now().toString());
        customerId = new CustomerDao().insert(customer).getId();
        new MembershipDao().insert(new Membership(0, customerId, PlanType.MONTHLY,
                new BigDecimal("500.00"), LocalDate.now().minusDays(10).toString(),
                LocalDate.now().plusDays(20).toString(), MembershipStatus.ACTIVE, 0));
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    private static Attendance checkIn(LocalDate day, String out) throws Exception {
        Attendance record = new Attendance(0, customerId, day.toString(), "09:00", out);
        return new AttendanceDao().insert(record);
    }

    private static Session session(LocalDate day, SessionStatus status, Integer slot)
            throws Exception {
        return new SessionDao().insert(new Session(0, customerId, trainerId, day.toString(),
                "11:00", 60, status, slot, null, new BigDecimal("250.00"), null, null));
    }

    @Test
    void theWindowedAttendanceReadKeepsTodayAndDropsTheHistory() throws Exception {
        LocalDate today = LocalDate.now();
        AttendanceDao dao = new AttendanceDao();
        int checkedInBefore = dao.countOn(today);
        int insideBefore = dao.findOpenVisits().size();

        checkIn(today, null);
        checkIn(today.minusDays(30), "10:00");

        List<Attendance> window = dao.findSince(today.minusDays(14));
        assertTrue(window.stream().noneMatch(record -> record.getDate().equals(today.minusDays(30).toString())),
                "a check-in from 30 days ago is outside the dashboard's window");
        assertEquals(checkedInBefore + 1, dao.countOn(today));
        assertEquals(insideBefore + 1, dao.findOpenVisits().size());
        assertEquals(window.stream().filter(r -> r.getDate().equals(today.toString())).count(),
                (long) dao.countOn(today),
                "the count and the rows in the window agree about today");
    }

    @Test
    void theWindowedSessionReadMatchesTheCountsPerSlot() throws Exception {
        LocalDate today = LocalDate.now();
        session(today, SessionStatus.CONFIRMED, null);
        session(today, SessionStatus.REQUESTED, null);

        List<Session> todays = new SessionDao().findOn(today);
        assertEquals(2, todays.size());
        assertTrue(todays.stream().allMatch(s -> s.getDate().equals(today.toString())));

        Map<Integer, Integer> bySlot = new SessionDao().confirmedCountBySlot();
        long confirmedWithSlot = new SessionDao().findAll().stream()
                .filter(s -> s.getStatus() == SessionStatus.CONFIRMED && s.getAvailabilityId() != null)
                .count();
        assertEquals(confirmedWithSlot,
                bySlot.values().stream().mapToInt(Integer::intValue).sum(),
                "the per-slot counts cover every confirmed session that carries a slot");
    }

    @Test
    void theCustomerCountsAgreeWithTheRows() throws Exception {
        List<Customer> rows = new CustomerDao().findAll();
        assertEquals(rows.size(), new CustomerDao().countAll());
        assertEquals(rows.stream().filter(c -> c.getStatus() == CustomerStatus.ACTIVE).count(),
                (long) new CustomerDao().countActive());
    }
}
