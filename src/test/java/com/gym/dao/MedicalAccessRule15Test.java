package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.cli.GymRulesHelper;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.MedicalProfile;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.ui.Data;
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

/**
 * Rule 15 and rule 16 on the medical profile, read and write. Rule 15 makes
 * {@code Customer.trainerId} authoritative for a member's medical access and the medical screen's
 * own contract (docs/ui/members/MEDICAL_PROFILE_UI.md 6.4) lets an ADMIN or MANAGER operator read
 * any profile; rule 16 restricts deleting one to {@code StaffRole.ADMIN}.
 *
 * <p>Both rules used to live outside the DAO — the read check inside
 * {@code GymRulesHelper.getMedicalProfileForTrainer}, which only the CLI menus call, and the
 * ADMIN-only deletion nowhere at all — so every JavaFX screen read clinical rows with no check
 * and any signed-in operator could create, edit or delete one. These tests pin the answers the
 * DAO gives now: the assigned trainer or an ADMIN/MANAGER operator reads, the same set writes,
 * and only an ADMIN deletes.
 */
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
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    /** A fresh member with its own phone numbers, so tests never collide on the roster. */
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

    // ---- rule 15: reads ----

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
        assertTrue(refused.getMessage().startsWith("Rule 15: Access denied"), refused.getMessage());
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

    // ---- rule 15: writes ----

    @Test
    void writingIsTheSameGateAsReading() throws Exception {
        int member = insertMember("Rule 15 Writer", assignedTrainerId);
        MedicalProfile profile = new MedicalProfile(0, member, "A+", "None", "None", "None",
                "None", "Dr. Hany", "01000000023", "Notes", LocalDate.now().toString());

        ValidationException refusedInsert = assertThrows(ValidationException.class, () ->
                new MedicalProfileDao().insert(profile, StaffRole.STAFF));
        assertTrue(refusedInsert.getMessage().startsWith("Rule 15: Access denied"),
                refusedInsert.getMessage());
        assertThrows(ValidationException.class, () ->
                new MedicalProfileDao().insert(profile, null));

        MedicalProfile saved = new MedicalProfileDao().insert(profile, StaffRole.MANAGER);
        assertTrue(saved.getId() > 0, "a manager records the profile");

        saved.setBloodType("AB-");
        ValidationException refusedUpdate = assertThrows(ValidationException.class, () ->
                new MedicalProfileDao().update(saved, StaffRole.STAFF));
        assertTrue(refusedUpdate.getMessage().startsWith("Rule 15: Access denied"),
                refusedUpdate.getMessage());

        new MedicalProfileDao().update(saved, StaffRole.ADMIN);
        assertEquals("AB-", new MedicalProfileDao()
                .findByCustomerIdForOperator(member, StaffRole.ADMIN).getBloodType());
    }

    // ---- rule 16: deletion ----

    @Test
    void onlyAnAdminDeletesAProfile() throws Exception {
        int member = insertMember("Rule 16 Delete", assignedTrainerId);
        MedicalProfile saved = insertProfile(member, StaffRole.ADMIN);

        ValidationException managerRefused = assertThrows(ValidationException.class, () ->
                new MedicalProfileDao().delete(saved.getId(), StaffRole.MANAGER));
        assertTrue(managerRefused.getMessage().startsWith("Rule 16: Access denied"),
                managerRefused.getMessage());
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

        assertTrue(MedicalProfileDao.operatorMayWrite(StaffRole.ADMIN));
        assertTrue(MedicalProfileDao.operatorMayWrite(StaffRole.MANAGER));
        assertFalse(MedicalProfileDao.operatorMayWrite(StaffRole.STAFF));
        assertFalse(MedicalProfileDao.operatorMayWrite(null));

        assertTrue(MedicalProfileDao.operatorMayDelete(StaffRole.ADMIN));
        assertFalse(MedicalProfileDao.operatorMayDelete(StaffRole.MANAGER));
        assertFalse(MedicalProfileDao.operatorMayDelete(StaffRole.STAFF));
        assertFalse(MedicalProfileDao.operatorMayDelete(null));
    }
}
