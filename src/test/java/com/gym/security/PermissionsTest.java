package com.gym.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.CustomerDao;
import com.gym.dao.TrainerDao;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Permission;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.ui.Data;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The permission matrix the user set: a manager runs staff accounts exactly as an admin does; a
 * staff member takes bookings, sells plans, records payments and writes medical notes, but may not
 * void or re-price a payment, change a plan or its price, edit coach data, or delete a coach;
 * deleting medical data is an admin's call; and a process with no operator may do none of it.
 *
 * <p>The refusals are asserted from the DAO, not from a controller, because that is where the
 * matrix is enforced: a screen that forgets to disable a button still cannot write the row.
 */
class PermissionsTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-permissions-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
    }

    @AfterAll
    static void cleanUp() throws Exception {
        SessionContext.signedOut();
        try (var paths = Files.walk(tempDir)) {
            paths.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }

    /** The matrix itself, walked in both directions for every action and every role. */
    @Test
    void everyPermissionIsAllowedExactlyFromItsFloor() {
        for (Permission permission : Permission.values()) {
            for (StaffRole role : StaffRole.values()) {
                boolean expected = rank(role) >= rank(permission.minimumRole());
                assertEquals(expected, Permissions.allows(role, permission),
                        permission + " for " + role);
            }
            assertFalse(Permissions.allows(null, permission),
                    "no operator may never " + permission.actionLabel());
        }
    }

    /** The user's answers, pinned one by one so a later edit has to argue with them. */
    @Test
    void theUsersAnswersAreTheOnesRecorded() {
        assertEquals(StaffRole.MANAGER, Permission.STAFF_ACCOUNT_WRITE.minimumRole());
        assertEquals(StaffRole.MANAGER, Permission.PAYMENT_VOID.minimumRole());
        assertEquals(StaffRole.MANAGER, Permission.PAYMENT_REPRICE.minimumRole());
        assertEquals(StaffRole.MANAGER, Permission.MEMBERSHIP_PLAN_CHANGE.minimumRole());
        assertEquals(StaffRole.MANAGER, Permission.TRAINER_EDIT.minimumRole());
        assertEquals(StaffRole.ADMIN, Permission.TRAINER_CREATE.minimumRole());
        assertEquals(StaffRole.ADMIN, Permission.TRAINER_DELETE.minimumRole());
        assertEquals(StaffRole.ADMIN, Permission.BOOKING_OVERRIDE.minimumRole());
        assertEquals(StaffRole.STAFF, Permission.MEDICAL_WRITE.minimumRole());
        assertEquals(StaffRole.ADMIN, Permission.MEDICAL_DELETE.minimumRole());
        assertEquals(StaffRole.STAFF, Permission.AVAILABILITY_WRITE.minimumRole());
        assertEquals(StaffRole.STAFF, Permission.BOOKING_WRITE.minimumRole());
    }

    /** The loud one: a write with nobody signed in is refused, and says so. */
    @Test
    void aWriteWithNoOperatorIsRefused() {
        SessionContext.signedOut();
        ValidationException refused = assertThrows(ValidationException.class,
                () -> new CustomerDao().insert(customer("01000000901")));
        assertTrue(refused.getMessage().contains("no operator is signed in"), refused.getMessage());
        assertTrue(refused.getMessage().contains("change a member"), refused.getMessage());
    }

    /** A staff member keeps the desk running, and is stopped exactly at the admin's line. */
    @Test
    void staffCanAddAMemberButCannotAddACoach() throws Exception {
        SessionContext.signedIn("desk", StaffRole.STAFF);
        Customer saved = new CustomerDao().insert(customer("01000000902"));
        assertTrue(saved.getId() > 0, "a staff member records a member");

        ValidationException refused = assertThrows(ValidationException.class,
                () -> new TrainerDao().insert(coach()));
        assertTrue(refused.getMessage().contains("add a coach"), refused.getMessage());
        assertTrue(refused.getMessage().contains("an admin"), refused.getMessage());
        assertTrue(refused.getMessage().contains("STAFF"), refused.getMessage());
    }

    /**
     * A manager edits coach data, which is the user's answer for the rate that lands on receipts,
     * and a staff member may not. Creating a coach stays an admin's, so the manager edits a coach
     * that already exists.
     */
    @Test
    void aManagerEditsCoachDataAndAStaffMemberCannot() throws Exception {
        assertFalse(Permissions.allows(StaffRole.STAFF, Permission.TRAINER_EDIT));
        assertTrue(Permissions.allows(StaffRole.MANAGER, Permission.TRAINER_EDIT));

        Trainer coach = new TrainerDao().findById(1);
        assertTrue(coach != null, "the seeded database has a coach to edit");

        SessionContext.signedIn("desk", StaffRole.STAFF);
        coach.setHourlyRate(new BigDecimal("199.00"));
        ValidationException refused = assertThrows(ValidationException.class,
                () -> new TrainerDao().update(coach));
        assertTrue(refused.getMessage().contains("edit coach data"), refused.getMessage());

        SessionContext.signedIn("manager", StaffRole.MANAGER);
        coach.setHourlyRate(new BigDecimal("199.00"));
        new TrainerDao().update(coach);
        assertEquals(0, new BigDecimal("199.00")
                .compareTo(new TrainerDao().findById(1).getHourlyRate()),
                "a manager's edit lands");
    }

    private static int rank(StaffRole role) {
        return switch (role) {
            case STAFF -> 1;
            case MANAGER -> 2;
            case ADMIN -> 3;
        };
    }

    private static Customer customer(String phone) {
        Customer customer = new Customer();
        customer.setFullName("Permission Test");
        customer.setPhone(phone);
        customer.setEmail("permissions@example.com");
        customer.setAddress("Cairo");
        customer.setJoinDate(LocalDate.now().minusDays(30).toString());
        customer.setEmergencyName("Permission Next Of Kin");
        customer.setEmergencyPhone("01000000904");
        customer.setStatus(CustomerStatus.ACTIVE);
        return customer;
    }

    private static Trainer coach() {
        return new Trainer(0, "Coach Permission", "01000000903", "permissions@example.com",
                "Strength", 5, "CPT", LocalDate.now().minusDays(30).toString(),
                new BigDecimal("250.00"));
    }
}
