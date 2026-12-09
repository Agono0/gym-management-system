package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.cli.GymRulesHelper;
import com.gym.exception.PermissionDeniedException;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.MedicalProfile;
import com.gym.model.Permission;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.security.Permissions;
import com.gym.ui.Data;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MedicalAccessRule15Test {

    private static final AtomicInteger PHONES = new AtomicInteger(1);

    private static Path tempDir;
    private static int assignedTrainerId;
    private static int otherTrainerId;
    private static int memberWithProfile;
    private static int memberWithoutTrainer;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-medical-access-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        SessionContext.signedIn("test operator", StaffRole.ADMIN);
        Data.ensureReady();
        List<Trainer> trainers = new TrainerDao().findAll();
        assertTrue(trainers.size() >= 2, "seeded trainers expected");
        assignedTrainerId = trainers.get(0).getId();
        otherTrainerId = trainers.get(1).getId();
        memberWithProfile = insertMember("Rule 15 Member", assignedTrainerId);
        memberWithoutTrainer = insertMember("Rule 15 Unassigned", null);
        insertProfile(memberWithProfile, StaffRole.ADMIN);
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    private static int insertMember(String name, Integer trainerId) throws Exception {
        int serial = PHONES.getAndIncrement();
        String phone = String.format("0100000%04d", serial);
        Customer customer = new CustomerDao().insert(new Customer(0, name, phone,
                "rule15." + serial + "@gymos.local", "Cairo", "1996-04-12", "male",
                name + " Contact", String.format("0110000%04d", serial),
                CustomerStatus.ACTIVE, LocalDate.now().toString(), trainerId));
        return customer.getId();
    }

    private static MedicalProfile insertProfile(int customerId, StaffRole caller) throws Exception {
        return new MedicalProfileDao().insert(new MedicalProfile(0, customerId, "O+",
                "Asthma", "Pollen", "Inhaler", "Left knee", "Dr. Nabil", "01000000003",
                "Cleared for light lifting", LocalDate.now().toString()), caller);
    }


    @Test
    void theAssignedTrainerReadsTheProfile() throws Exception {
        MedicalProfile profile = new MedicalProfileDao()
                .findByCustomerIdForTrainer(memberWithProfile, assignedTrainerId);
        assertNotNull(profile, "the assigned trainer is the member's medical authority");
        assertEquals("O+", profile.getBloodType());
    }

    @Test
    void anotherTrainerIsRefused() {
        ValidationException refused = assertThrows(ValidationException.class, () ->
                new MedicalProfileDao().findByCustomerIdForTrainer(memberWithProfile, otherTrainerId));
        assertTrue(refused.getMessage().contains("is not the assigned trainer for customer #"),
                refused.getMessage());
    }

    @Test
    void aMemberWithNoAssignedTrainerRefusesEveryTrainer() {
        ValidationException refused = assertThrows(ValidationException.class, () ->
                new MedicalProfileDao()
                        .findByCustomerIdForTrainer(memberWithoutTrainer, assignedTrainerId));
        assertTrue(refused.getMessage().contains("is not the assigned trainer"), refused.getMessage());
    }

    @Test
    void anUnknownMemberIsReportedAsMissingRatherThanAsARule15Refusal() {
        ValidationException missing = assertThrows(ValidationException.class, () ->
                new MedicalProfileDao().findByCustomerIdForTrainer(999999, assignedTrainerId));
        assertEquals("Customer not found with id: 999999", missing.getMessage());
    }

    @Test
    void administratorsAndManagersReadAnyProfile() throws Exception {
        assertNotNull(new MedicalProfileDao()
                .findByCustomerIdForOperator(memberWithProfile, StaffRole.ADMIN));
        assertNotNull(new MedicalProfileDao()
                .findByCustomerIdForOperator(memberWithProfile, StaffRole.MANAGER));
    }

    @Test
    void staffAndSignedOutSessionsReadNothing() {
        assertThrows(ValidationException.class, () -> new MedicalProfileDao()
                .findByCustomerIdForOperator(memberWithProfile, StaffRole.STAFF));
        assertThrows(ValidationException.class, () -> new MedicalProfileDao()
                .findByCustomerIdForOperator(memberWithProfile, null));
        assertThrows(ValidationException.class, () ->
                new MedicalProfileDao().findAllForOperator(StaffRole.STAFF));
        assertThrows(ValidationException.class, () ->
                new MedicalProfileDao().findAllForOperator(null));
    }

    @Test
    void theBulkReadAnswersThroughTheSameGate() throws Exception {
        List<MedicalProfile> all = new MedicalProfileDao().findAllForOperator(StaffRole.MANAGER);
        assertTrue(all.stream().anyMatch(profile -> profile.getCustomerId() == memberWithProfile),
                "a manager's bulk load includes the member's profile");
    }

    @Test
    void theCliHelperAnswersThroughTheSameRule() throws Exception {
        GymRulesHelper rules = new GymRulesHelper();
        assertNotNull(rules.getMedicalProfileForTrainer(assignedTrainerId, memberWithProfile),
                "the CLI trainer menu still reads an assigned member's profile");
        assertThrows(ValidationException.class, () ->
                rules.getMedicalProfileForTrainer(otherTrainerId, memberWithProfile));
    }


    @Test
    void writingIsTheSameGateAsReading() throws Exception {
        int member = insertMember("Rule 15 Writer", assignedTrainerId);
        MedicalProfile profile = new MedicalProfile(0, member, "A+", "None", "None", "None",
                "None", "Dr. Hany", "01000000023", "Notes", LocalDate.now().toString());

        PermissionDeniedException refusedInsert = assertThrows(PermissionDeniedException.class,
                () -> new MedicalProfileDao().insert(profile, StaffRole.STAFF));
        assertTrue(refusedInsert.getMessage().contains("may not write the medical profile"),
                refusedInsert.getMessage());
        assertEquals(Permission.MEDICAL_WRITE, refusedInsert.permission(),
                "the refusal names the action, so a screen can say it in its own language");
        assertEquals(Permission.MEDICAL_WRITE.minimumRole(), refusedInsert.requiredRole());
        assertEquals(StaffRole.STAFF, refusedInsert.operatorRole());
        assertThrows(ValidationException.class, () ->
                new MedicalProfileDao().insert(profile, null));

        MedicalProfile saved = new MedicalProfileDao().insert(profile, StaffRole.MANAGER);
        assertTrue(saved.getId() > 0, "a manager records the profile");

        saved.setBloodType("AB-");
        PermissionDeniedException refusedUpdate = assertThrows(PermissionDeniedException.class,
                () -> new MedicalProfileDao().update(saved, StaffRole.STAFF));
        assertTrue(refusedUpdate.getMessage().contains("may not write the medical profile"),
                refusedUpdate.getMessage());
        assertEquals(Permission.MEDICAL_WRITE, refusedUpdate.permission());

        new MedicalProfileDao().update(saved, StaffRole.ADMIN);
        assertEquals("AB-", new MedicalProfileDao()
                .findByCustomerIdForOperator(member, StaffRole.ADMIN).getBloodType());
    }


    @Test
    void onlyAnAdminDeletesAProfile() throws Exception {
        int member = insertMember("Rule 16 Delete", assignedTrainerId);
        MedicalProfile saved = insertProfile(member, StaffRole.ADMIN);

        PermissionDeniedException managerRefused = assertThrows(PermissionDeniedException.class,
                () -> new MedicalProfileDao().delete(saved.getId(), StaffRole.MANAGER));
        assertTrue(managerRefused.getMessage().contains("may not delete medical profile #"),
                managerRefused.getMessage());
        assertEquals(Permission.MEDICAL_DELETE, managerRefused.permission());
        assertEquals(StaffRole.ADMIN, managerRefused.requiredRole());
        assertEquals(StaffRole.MANAGER, managerRefused.operatorRole());
        assertThrows(ValidationException.class, () ->
                new MedicalProfileDao().delete(saved.getId(), StaffRole.STAFF));
        assertThrows(ValidationException.class, () ->
                new MedicalProfileDao().delete(saved.getId(), null));
        assertNotNull(new MedicalProfileDao().findById(saved.getId()),
                "a refused delete leaves the row in place");

        new MedicalProfileDao().delete(saved.getId(), StaffRole.ADMIN);
        assertNull(new MedicalProfileDao().findById(saved.getId()));
    }

    @Test
    void thePredicatesNameTheAllowedRoles() {
        assertTrue(MedicalProfileDao.operatorMayRead(StaffRole.ADMIN));
        assertTrue(MedicalProfileDao.operatorMayRead(StaffRole.MANAGER));
        assertFalse(MedicalProfileDao.operatorMayRead(StaffRole.STAFF));
        assertFalse(MedicalProfileDao.operatorMayRead(null));

        for (StaffRole role : new StaffRole[] {null, StaffRole.STAFF, StaffRole.MANAGER,
                StaffRole.ADMIN}) {
            assertEquals(Permissions.allows(role, Permission.MEDICAL_WRITE),
                    MedicalProfileDao.operatorMayWrite(role),
                    "rule 15 write for " + role + ": the predicate and the matrix disagree");
            assertEquals(Permissions.allows(role, Permission.MEDICAL_DELETE),
                    MedicalProfileDao.operatorMayDelete(role),
                    "rule 16 delete for " + role + ": the predicate and the matrix disagree");
        }
    }
}
