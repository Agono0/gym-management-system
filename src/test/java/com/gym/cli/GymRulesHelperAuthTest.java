package com.gym.cli;

import com.gym.dao.AdministratorDao;
import com.gym.exception.ValidationException;
import com.gym.model.Administrator;
import com.gym.model.StaffRole;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import com.gym.util.Passwords;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The CLI sign-in path ({@link GymRulesHelper#authenticate}) against an isolated temp SQLite
 * file: demo credentials, wrong-password refusal, legacy-row upgrade, rule-16 inactive block
 * and reset-password persistence through the DAO write the staff screen performs.
 */
class GymRulesHelperAuthTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-cli-auth-test");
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
    void demoCredentialsSignInThroughCliPath() throws Exception {
        Administrator admin = new GymRulesHelper().authenticate("admin", "admin123");
        assertEquals(StaffRole.ADMIN, admin.getRole());
    }

    @Test
    void wrongPasswordIsRefused() {
        assertThrows(ValidationException.class,
                () -> new GymRulesHelper().authenticate("admin", "not-the-password"));
    }

    @Test
    void legacyPlaintextRowUpgradesThroughCliPath() throws Exception {
        AdministratorDao dao = new AdministratorDao();
        Administrator legacy = dao.findByUsername("manager");
        legacy.setPasswordHash("mgr123");
        dao.update(legacy);
        assertFalse(Passwords.isHashed(dao.findByUsername("manager").getPasswordHash()));

        new GymRulesHelper().authenticate("manager", "mgr123");

        String upgraded = dao.findByUsername("manager").getPasswordHash();
        assertTrue(Passwords.isHashed(upgraded));
        assertThrows(ValidationException.class,
                () -> new GymRulesHelper().authenticate("manager", "wrong"));
    }

    @Test
    void inactiveAccountIsBlockedRule16() {
        ValidationException blocked = assertThrows(ValidationException.class,
                () -> new GymRulesHelper().authenticate("oldstaff", "old123"));
        assertTrue(blocked.getMessage().contains("Rule 16"));
    }

    @Test
    void resetPasswordPersistsThroughDaoWrite() throws Exception {
        // The exact write the staff screen's reset flow performs: hash, then DAO update.
        AdministratorDao dao = new AdministratorDao();
        Administrator staff = dao.findByUsername("staff");
        staff.setPasswordHash(Passwords.hash("newpass1".toCharArray()));
        dao.update(staff);

        new GymRulesHelper().authenticate("staff", "newpass1");
        assertThrows(ValidationException.class,
                () -> new GymRulesHelper().authenticate("staff", "staff123"));
        assertEquals(Data.AuthResult.Status.OK, Data.authenticate("staff", "newpass1").kind());
        // Restore the documented demo credential for the other tests.
        staff.setPasswordHash(Passwords.hash("staff123".toCharArray()));
        dao.update(staff);
    }
}
