package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.dao.CustomerDao;
import com.gym.dao.TrainerDao;
import com.gym.dao.WorkoutProgramDao;
import com.gym.model.Customer;
import com.gym.model.Trainer;
import com.gym.model.WorkoutProgram;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The next programme version is counted per member, the way the schema counts it.
 *
 * {@code WorkoutProgramDao.validate} refuses a version that already exists for the customer
 * (unique on {@code customer_id, version}), but the workout screen counted only the loaded
 * programme's own versions. A member holding "Strength v1" and "Mobility v2" got v2 offered for
 * the next "Strength" save, and the DAO refused it every time. The console already counted the
 * member's programmes; the screen now matches both.
 */
class WorkoutNextVersionTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-workout-version-test");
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

    @Test
    void theNextVersionIsPerMemberAndTheDaoAcceptsIt() throws Exception {
        Customer customer = new CustomerDao().findAll().get(0);
        Trainer trainer = new TrainerDao().findAll().get(0);
        String today = LocalDate.now().toString();
        WorkoutProgramDao dao = new WorkoutProgramDao();
        // The seed already gives this member programmes, so the versions start from whatever the
        // member's counter says next rather than from 1.
        int base = WorkoutController.nextVersion(customer.getId());
        dao.insert(new WorkoutProgram(0, customer.getId(), trainer.getId(),
                "Strength Block", "Squat 4x8", base, today));
        dao.insert(new WorkoutProgram(0, customer.getId(), trainer.getId(),
                "Mobility Block", "Hip openers", base + 1, today));

        assertEquals(base + 2, WorkoutController.nextVersion(customer.getId()),
                "the counter follows the member's highest version, not the programme's");
        // The version the screen would save for the first programme is one the DAO accepts; with
        // a per-programme counter it was base + 1, which the member's second programme already used.
        dao.insert(new WorkoutProgram(0, customer.getId(), trainer.getId(),
                "Strength Block", "Squat 5x5", WorkoutController.nextVersion(customer.getId()), today));
    }
}
