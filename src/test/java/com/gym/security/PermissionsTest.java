package com.gym.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.AdministratorDao;
import com.gym.dao.CustomerDao;
import com.gym.dao.PaymentDao;
import com.gym.dao.TrainerDao;
import com.gym.exception.PermissionDeniedException;
import com.gym.exception.ValidationException;
import com.gym.model.Administrator;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.MedicalProfile;
import com.gym.model.Payment;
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
import com.gym.support.NoOperator;

/**
 * The permission matrix the user set: a manager runs staff accounts exactly as an admin does; a
 * staff member takes bookings, sells plans and records payments, but may not void or re-price a
 * payment, change a plan or its price, edit coach data, delete a coach, or write a medical note;
 * writing one is a manager's call and deleting one is an admin's (rule 15 and rule 16); and a
 * process with no operator may do none of it.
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
        assertEquals(StaffRole.MANAGER, Permission.MEDICAL_WRITE.minimumRole());
        assertEquals(StaffRole.ADMIN, Permission.MEDICAL_DELETE.minimumRole());
        assertEquals(StaffRole.STAFF, Permission.AVAILABILITY_WRITE.minimumRole());
        assertEquals(StaffRole.STAFF, Permission.BOOKING_WRITE.minimumRole());
    }

    /**
     * The loud one: a write with nobody signed in is refused, and says so. {@code @NoOperator} keeps
     * the test extension from signing an admin in, so this is the real default and not a case the
     * extension could have rescued.
     */
    @Test
    @NoOperator
    void aWriteWithNoOperatorIsRefused() {
        assertTrue(SessionContext.role() == null, "this test runs with nobody signed in");
        PermissionDeniedException refused = assertThrows(PermissionDeniedException.class,
                () -> new CustomerDao().insert(customer("01000000901")));
        assertEquals(Permission.CUSTOMER_WRITE, refused.permission());
        assertEquals(StaffRole.STAFF, refused.requiredRole());
        assertTrue(refused.operatorRole() == null, "nobody is signed in");
        assertTrue(refused.getMessage().contains("no operator is signed in"), refused.getMessage());
        assertTrue(refused.getMessage().contains("change a member"), refused.getMessage());
    }

    /**
     * The gate on a control and the refusal in the DAO must give the same answer for every role,
     * or a screen would disable a button the DAO would have allowed, which is the same bug wearing
     * a friendlier face. Both read the matrix, and this walks the writes the gate covers.
     */
    @Test
    void theGateAndTheDaoAnswerTheSameForEveryRole() throws Exception {
        record Guarded(String name, Permission permission, java.util.function.Supplier<Object> write) {
        }
        java.util.List<Guarded> writes = java.util.List.of(
                new Guarded("staff account", Permission.STAFF_ACCOUNT_WRITE,
                        () -> attempt(() -> new AdministratorDao().insert(staffAccount()))),
                new Guarded("add a coach", Permission.TRAINER_CREATE,
                        () -> attempt(() -> new TrainerDao().insert(coach()))),
                new Guarded("edit a coach", Permission.TRAINER_EDIT, () -> attempt(() -> {
                    Trainer existing = new TrainerDao().findById(1);
                    existing.setHourlyRate(new BigDecimal("231.00"));
                    new TrainerDao().update(existing);
                })),
                // Voiding is checked below with a fresh payment per role: a void is a one-way
                // door, so one row cannot be voided again for the next role.
                new Guarded("sell a plan", Permission.MEMBERSHIP_SELL, () -> attempt(() ->
                        new com.gym.dao.MembershipDao().insert(sellableAgreement()))),
                new Guarded("change a membership", Permission.MEMBERSHIP_WRITE, () -> attempt(() -> {
                    com.gym.model.Membership existing =
                            new com.gym.dao.MembershipDao().findById(1);
                    existing.setFrozenDays(existing.getFrozenDays());
                    new com.gym.dao.MembershipDao().update(existing);
                })),
                new Guarded("change a member", Permission.CUSTOMER_WRITE, () -> attempt(() ->
                        new CustomerDao().insert(customer("0100000" + (9000 + ROLE_SEQ.incrementAndGet()))))),
                new Guarded("book a session", Permission.BOOKING_WRITE, () -> attempt(() ->
                        new com.gym.dao.SessionDao().insert(bookableSession()))),
                new Guarded("write a programme", Permission.WORKOUT_WRITE, () -> attempt(() ->
                        new com.gym.dao.WorkoutProgramDao().insert(new com.gym.model.WorkoutProgram(
                                0, 1, 1, "Permission programme " + ROLE_SEQ.incrementAndGet(),
                                "[]", 1000 + ROLE_SEQ.incrementAndGet(),
                                LocalDate.now().toString())))),
                new Guarded("set availability", Permission.AVAILABILITY_WRITE, () -> attempt(() ->
                        new com.gym.dao.TrainerAvailabilityDao().insert(openSlot()))),
                new Guarded("record a payment", Permission.PAYMENT_WRITE, () -> attempt(() -> {
                    com.gym.model.Membership agreement =
                            new com.gym.dao.MembershipDao().insert(sellableAgreement());
                    new PaymentDao().insert(freshPayment(agreement.getId()));
                })));

        for (Guarded guarded : writes) {
            for (StaffRole role : new StaffRole[] {null, StaffRole.STAFF, StaffRole.MANAGER,
                    StaffRole.ADMIN}) {
                if (role == null) {
                    SessionContext.signedOut();
                } else {
                    SessionContext.signedIn("agreement", role);
                }
                boolean allowed = guarded.write().get() == null;
                assertEquals(Permissions.allows(role, guarded.permission()), allowed,
                        guarded.name() + " for " + role + ": the DAO and the matrix disagree");
            }
        }
        // A void is a one-way door (rule 19), so each role gets its own payment to void.
        for (StaffRole role : new StaffRole[] {null, StaffRole.STAFF, StaffRole.MANAGER,
                StaffRole.ADMIN}) {
            SessionContext.signedIn("fixture", StaffRole.ADMIN);
            Payment fresh = new PaymentDao().insert(freshPayment(
                    new com.gym.dao.MembershipDao().insert(sellableAgreement()).getId()));
            if (role == null) {
                SessionContext.signedOut();
            } else {
                SessionContext.signedIn("agreement", role);
            }
            boolean allowed = attempt(() -> {
                fresh.setVoided(true);
                fresh.setVoidReason("permission agreement test");
                fresh.setVoidedDate(LocalDate.now().toString());
                new PaymentDao().update(fresh);
            }) == null;
            assertEquals(Permissions.allows(role, Permission.PAYMENT_VOID), allowed,
                    "void a payment for " + role + ": the DAO and the matrix disagree");
        }
        // A medical note is the DAO that reads the caller's role as an argument rather than from
        // the session, so it is walked on its own. Rule 3 gives a member one profile, so each role
        // gets a member of its own: the allowed roles would otherwise trip the duplicate rule and
        // read as a refusal.
        for (StaffRole role : new StaffRole[] {null, StaffRole.STAFF, StaffRole.MANAGER,
                StaffRole.ADMIN}) {
            SessionContext.signedIn("fixture", StaffRole.ADMIN);
            int member = new CustomerDao().insert(customer(
                    "0100000" + (9600 + ROLE_SEQ.incrementAndGet()))).getId();
            MedicalProfile note = medicalNote(member);
            boolean allowed = attempt(() -> new com.gym.dao.MedicalProfileDao().insert(note, role))
                    == null;
            assertEquals(Permissions.allows(role, Permission.MEDICAL_WRITE), allowed,
                    "write a medical note for " + role + ": the DAO and the matrix disagree");
        }
        // Deleting a coach needs a coach nothing points at, and one per role: a delete is a
        // one-way door, so the row cannot be offered to the next role.
        java.util.Deque<Integer> doomed = new java.util.ArrayDeque<>();
        SessionContext.signedIn("fixture", StaffRole.ADMIN);
        for (int i = 0; i < 4; i++) {
            doomed.add(new TrainerDao().insert(doomedCoach()).getId());
        }
        for (StaffRole role : new StaffRole[] {null, StaffRole.STAFF, StaffRole.MANAGER,
                StaffRole.ADMIN}) {
            if (role == null) {
                SessionContext.signedOut();
            } else {
                SessionContext.signedIn("agreement", role);
            }
            int trainerId = doomed.poll();
            boolean allowed = attempt(() -> new TrainerDao().delete(trainerId)) == null;
            assertEquals(Permissions.allows(role, Permission.TRAINER_DELETE), allowed,
                    "delete a coach for " + role + ": the DAO and the matrix disagree");
        }
        SessionContext.signedIn("test operator", StaffRole.ADMIN);
    }

    /** A coach with a phone of its own, so four of them can be created in one test. */
    private static Trainer doomedCoach() {
        String phone = "011" + String.format("%08d", 70000000 + ROLE_SEQ.incrementAndGet());
        return new Trainer(0, "Coach Doomed", phone, "doomed@example.com",
                "Strength", 3, "CPT", LocalDate.now().minusDays(10).toString(),
                new BigDecimal("200.00"));
    }

    /** An agreement to sell, on a seeded member. */
    private static com.gym.model.Membership sellableAgreement() {
        com.gym.model.Membership agreement = new com.gym.model.Membership();
        agreement.setCustomerId(1);
        agreement.setPlan(com.gym.model.PlanType.MONTHLY);
        agreement.setPrice(new BigDecimal("500.00"));
        agreement.setStartDate(LocalDate.now().toString());
        agreement.setEndDate(LocalDate.now().plusDays(30).toString());
        agreement.setStatus(com.gym.model.MembershipStatus.ACTIVE);
        agreement.setFrozenDays(0);
        return agreement;
    }

    /**
     * A requested session on a day of its own. Rule 20 refuses a coach who is already taken at
     * that time, so each role books a different day rather than the same hour four times.
     */
    private static com.gym.model.Session bookableSession() {
        int n = ROLE_SEQ.incrementAndGet();
        return new com.gym.model.Session(0, 1, 1,
                LocalDate.now().plusDays(200 + n).toString(), "08:00", 60,
                com.gym.model.SessionStatus.REQUESTED, null, null, BigDecimal.ZERO, null, null);
    }

    /** An open slot on a day far enough out that no other test's fixture can collide with it. */
    private static com.gym.model.TrainerAvailability openSlot() {
        com.gym.model.TrainerAvailability slot = new com.gym.model.TrainerAvailability();
        slot.setTrainerId(1);
        slot.setDate(LocalDate.now().plusDays(120 + ROLE_SEQ.incrementAndGet()).toString());
        slot.setStartTime("09:00");
        slot.setEndTime("10:00");
        slot.setMaxCustomers(4);
        return slot;
    }

    /** A medical note on the member the test just created. */
    private static MedicalProfile medicalNote(int customerId) {
        return new MedicalProfile(0, customerId, "O+", "Asthma", "Pollen", "Inhaler",
                "Left knee", "Dr. Nabil", "01000000003", "Cleared for light lifting",
                LocalDate.now().toString());
    }

    /** A counter so each role's fixture row carries a phone no other test has used. */
    private static final java.util.concurrent.atomic.AtomicInteger ROLE_SEQ =
            new java.util.concurrent.atomic.AtomicInteger();

    /** A payment with the fields the DAO requires, against the agreement it settles. */
    private static Payment freshPayment(int membershipId) {
        Payment payment = new Payment();
        payment.setCustomerId(1);
        // Rule 12: a payment links to exactly one target, and the caller owns the agreement, so
        // this method never invents one behind the test's back.
        payment.setMembershipId(membershipId);
        payment.setAmount(new BigDecimal("120.00"));
        payment.setMethod(com.gym.model.PaymentMethod.CASH);
        payment.setDate(LocalDate.now().toString());
        payment.setReceiptNo("PERM-" + System.nanoTime());
        return payment;
    }

    /** Runs a write and reports whether it was allowed, without failing on a refusal. */
    private static Object attempt(org.junit.jupiter.api.function.Executable write) {
        try {
            write.execute();
            return null;
        } catch (PermissionDeniedException refused) {
            return refused;
        } catch (Throwable other) {
            // Not a permission answer: a broken fixture would otherwise read as a refusal and make
            // the matrix look stricter than it is.
            throw new IllegalStateException("the write failed for a reason other than permission: "
                    + other, other);
        }
    }

    private static Administrator staffAccount() {
        Administrator admin = new Administrator();
        admin.setFullName("Permission Staff");
        long stamp = System.nanoTime();
        admin.setUsername("perm-staff-" + stamp);
        admin.setPhone("010" + String.format("%08d", (stamp / 1000) % 100000000L));
        admin.setEmail("perm-staff@example.com");
        admin.setPasswordHash("pbkdf2$test$permission-agreement");
        admin.setRole(StaffRole.STAFF);
        return admin;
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
        // A fresh phone each time: the same one twice would be a duplicate, which reads as a
        // refusal and would look like the matrix disagreeing with itself.
        String phone = "010" + String.format("%08d", (System.nanoTime() / 1000) % 100000000L);
        return new Trainer(0, "Coach Permission", phone, "permissions@example.com",
                "Strength", 5, "CPT", LocalDate.now().minusDays(30).toString(),
                new BigDecimal("250.00"));
    }
}
