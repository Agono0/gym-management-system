package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.InvalidFieldException;
import com.gym.exception.ValidationException;
import com.gym.model.Administrator;
import com.gym.model.Attendance;
import com.gym.model.AvailabilityStatus;
import com.gym.model.Customer;
import com.gym.model.Equipment;
import com.gym.model.EquipmentCondition;
import com.gym.model.EquipmentStatus;
import com.gym.model.ProgressRecord;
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
 * Regression tests for the DAO hardening ported from the frozen submission snapshot: rows==0
 * guards on update/delete, reference-protected deletes, case-insensitive username uniqueness,
 * NaN/Infinity guards, session status transition REQUESTED to CANCELLED, slot overlap rejection
 * and capacity-shrink protection. Runs against a temporary seeded SQLite database.
 */
class DaoHardeningTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-dao-hardening-test");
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

    private static int firstCustomerId() throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(!customers.isEmpty(), "seeded customers expected");
        return customers.get(0).getId();
    }

    private static int firstTrainerId() throws Exception {
        List<Trainer> trainers = new TrainerDao().findAll();
        assertTrue(!trainers.isEmpty(), "seeded trainers expected");
        return trainers.get(0).getId();
    }

    @Test
    void updateAndDeleteOfMissingRowsThrowValidation() throws Exception {
        EquipmentDao dao = new EquipmentDao();
        assertThrows(ValidationException.class, () -> dao.delete(999_999));
        Equipment ghost = new Equipment(999_999, "Ghost", "Cardio", "2024-01-01",
                EquipmentCondition.NEW, EquipmentStatus.AVAILABLE, null);
        assertThrows(ValidationException.class, () -> dao.update(ghost));
    }

    @Test
    void equipmentPurchaseDateCannotBeInTheFuture() {
        InvalidFieldException refused = assertThrows(InvalidFieldException.class,
                () -> new Equipment(0, "Time Machine Treadmill", "Cardio",
                        LocalDate.now().plusDays(3).toString(), EquipmentCondition.NEW,
                        EquipmentStatus.AVAILABLE, null));
        assertTrue(refused.getMessage().contains("future"), refused.getMessage());
    }

    @Test
    void customerDeleteRefusesReferencedAndMissing() throws Exception {
        CustomerDao dao = new CustomerDao();
        assertThrows(ValidationException.class, () -> dao.delete(999_999));
        int customerId = firstCustomerId(); // seeded customers carry memberships/payments
        ValidationException ex = assertThrows(ValidationException.class, () -> dao.delete(customerId));
        assertTrue(ex.getMessage().contains("referenced"), ex.getMessage());
    }

    @Test
    void administratorUsernameUniquenessIsCaseInsensitive() throws Exception {
        AdministratorDao dao = new AdministratorDao();
        List<Administrator> admins = dao.findAll();
        assertTrue(!admins.isEmpty(), "seeded admins expected");
        String existing = admins.get(0).getUsername();
        String flipped = existing.toUpperCase().equals(existing)
                ? existing.toLowerCase() : existing.toUpperCase();
        Administrator dupe = new Administrator();
        dupe.setUsername(flipped);
        dupe.setFullName("Duplicate Admin");
        dupe.setPasswordHash("x");
        dupe.setRole(admins.get(0).getRole());
        assertThrows(ValidationException.class, () -> dao.insert(dupe));
    }

    @Test
    void progressRecordRejectsNaNAndInfiniteWeights() throws Exception {
        int customerId = firstCustomerId();
        String date = LocalDate.now().toString();
        assertThrows(InvalidFieldException.class,
                () -> new ProgressRecord(0, customerId, date, Double.NaN, 20.0, null, null, null));
        assertThrows(InvalidFieldException.class,
                () -> new ProgressRecord(0, customerId, date, Double.POSITIVE_INFINITY, 20.0, null, null, null));
        assertThrows(InvalidFieldException.class,
                () -> new ProgressRecord(0, customerId, date, 80.0, 20.0, null, Double.NaN, null));
    }

    @Test
    void requestedSessionMayBecomeCancelled() throws Exception {
        SessionDao dao = new SessionDao();
        int customerId = firstCustomerId();
        int trainerId = firstTrainerId();
        Session s = dao.insert(new Session(0, customerId, trainerId,
                LocalDate.now().plusDays(5).toString(), "07:30", 60,
                SessionStatus.REQUESTED, null, null, new BigDecimal("30.00"), null, "to be declined"));
        s.setStatus(SessionStatus.CANCELLED);
        s.setCancelReason("member withdrew the request");
        assertDoesNotThrow(() -> dao.update(s));
    }

    @Test
    void availabilityOverlapAndCapacityShrinkRejected() throws Exception {
        TrainerAvailabilityDao availDao = new TrainerAvailabilityDao();
        SessionDao sessionDao = new SessionDao();
        int trainerId = firstTrainerId();
        int customerId = firstCustomerId();
        String date = LocalDate.now().plusDays(9).toString();

        TrainerAvailability slot = availDao.insert(new TrainerAvailability(0, trainerId, date,
                "10:00", "11:00", 2, AvailabilityStatus.OPEN));
        TrainerAvailability overlapping = new TrainerAvailability(0, trainerId, date,
                "10:30", "11:30", 2, AvailabilityStatus.OPEN);
        assertThrows(ValidationException.class, () -> availDao.insert(overlapping));
        TrainerAvailability adjacent = new TrainerAvailability(0, trainerId, date,
                "11:00", "12:00", 2, AvailabilityStatus.OPEN);
        assertDoesNotThrow(() -> availDao.insert(adjacent));

        sessionDao.insert(new Session(0, customerId, trainerId, date, "10:00", 60,
                SessionStatus.CONFIRMED, slot.getId(), null, new BigDecimal("40.00"), null, "a"));
        int secondCustomer = new CustomerDao().findAll().get(1).getId();
        sessionDao.insert(new Session(0, secondCustomer, trainerId, date, "10:00", 60,
                SessionStatus.CONFIRMED, slot.getId(), null, new BigDecimal("40.00"), null, "b"));

        slot.setMaxCustomers(1);
        assertThrows(ValidationException.class, () -> availDao.update(slot));
        slot.setMaxCustomers(2);
        assertDoesNotThrow(() -> availDao.update(slot));
    }

    @Test
    void attendanceUpdateCannotCollideWithAnotherRowSameDay() throws Exception {
        AttendanceDao dao = new AttendanceDao();
        String today = LocalDate.now().toString();
        String yesterday = LocalDate.now().minusDays(1).toString();
        // Pick a seeded customer with no attendance row yet on either date.
        int customerId = -1;
        for (Customer c : new CustomerDao().findAll()) {
            boolean clash = false;
            for (Attendance a : dao.findAll()) {
                if (a.getCustomerId() == c.getId()
                        && (today.equals(a.getDate()) || yesterday.equals(a.getDate()))) {
                    clash = true;
                    break;
                }
            }
            boolean covered = false;
            for (com.gym.model.Membership m : new MembershipDao().findByCustomerId(c.getId())) {
                if (m.getStatus() == com.gym.model.MembershipStatus.ACTIVE
                        && m.getEndDate() != null
                        && LocalDate.parse(m.getEndDate()).compareTo(LocalDate.now()) >= 0) {
                    covered = true;
                    break;
                }
            }
            if (!clash && covered) {
                customerId = c.getId();
                break;
            }
        }
        assertTrue(customerId > 0, "a seeded customer without attendance today/yesterday is expected");
        dao.insert(new Attendance(0, customerId, today, "08:00", null));
        Attendance second = dao.insert(new Attendance(0, customerId, yesterday, "08:15", null));
        second.setDate(today);
        assertThrows(ValidationException.class, () -> dao.update(second));
    }
}
