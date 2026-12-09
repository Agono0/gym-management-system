package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.PermissionDeniedException;
import com.gym.exception.ValidationException;
import com.gym.model.Administrator;
import com.gym.model.StaffRole;
import com.gym.ui.Data;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import com.gym.util.Passwords;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class StaffAccountSafetyNetTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-staff-safety-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
    }

    @AfterEach
    void restoreAdminSession() {
        SessionContext.signedIn("test", StaffRole.ADMIN);
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    private static Administrator newAdmin(String username, StaffRole role) throws Exception {
        return new Administrator(0, "Safety Net " + username, username,
                Passwords.hash("Passw0rd!".toCharArray()), role, "01012345678", "",
                true, LocalDate.now().toString());
    }

    private static Administrator theOnlyActiveAdmin() throws Exception {
        List<Administrator> all = new AdministratorDao().findAll();
        Administrator found = null;
        int activeAdmins = 0;
        for (Administrator admin : all) {
            if (admin.isActive() && admin.getRole() == StaffRole.ADMIN) {
                found = admin;
                activeAdmins++;
            }
        }
        assertEquals(1, activeAdmins, "the seeded database is expected to hold one active admin");
        return found;
    }

    @Test
    void theLastActiveAdminCannotBeDeleted() throws Exception {
        Administrator last = theOnlyActiveAdmin();
        ValidationException refused = assertThrows(ValidationException.class,
                () -> new AdministratorDao().delete(last.getId()));
        assertTrue(refused.getMessage().contains("no one who can manage staff"), refused.getMessage());
        assertTrue(new AdministratorDao().findById(last.getId()) != null,
                "the refused delete must leave the row in place");
    }

    @Test
    void theLastActiveAdminCannotBeDemotedOrDeactivated() throws Exception {
        Administrator last = theOnlyActiveAdmin();

        Administrator demoted = new AdministratorDao().findById(last.getId());
        demoted.setRole(StaffRole.MANAGER);
        ValidationException refusedDemotion = assertThrows(ValidationException.class,
                () -> new AdministratorDao().update(demoted));
        assertTrue(refusedDemotion.getMessage().contains("no one who can manage staff"),
                refusedDemotion.getMessage());

        Administrator deactivated = new AdministratorDao().findById(last.getId());
        deactivated.setActive(false);
        ValidationException refusedDeactivation = assertThrows(ValidationException.class,
                () -> new AdministratorDao().update(deactivated));
        assertTrue(refusedDeactivation.getMessage().contains("no one who can manage staff"),
                refusedDeactivation.getMessage());

        Administrator after = new AdministratorDao().findById(last.getId());
        assertEquals(StaffRole.ADMIN, after.getRole(), "the refused update must not change the role");
        assertTrue(after.isActive(), "the refused update must not deactivate the account");
    }

    @Test
    void aSecondActiveAdminMakesOneOfThemDeletable() throws Exception {
        Administrator extra = new AdministratorDao().insert(newAdmin("safety-net-second", StaffRole.ADMIN));
        assertDoesNotThrow(() -> new AdministratorDao().delete(extra.getId()));
    }

    @Test
    void staffMayNotWriteStaffAccountsAtAll() throws Exception {
        SessionContext.signedIn("staff member", StaffRole.STAFF);
        Administrator attempt = newAdmin("safety-net-staff-write", StaffRole.STAFF);
        PermissionDeniedException refused = assertThrows(PermissionDeniedException.class,
                () -> new AdministratorDao().insert(attempt));
        assertEquals(StaffRole.MANAGER, refused.requiredRole());
        assertTrue(new AdministratorDao().findByUsername("safety-net-staff-write") == null,
                "the refused insert must not write a row");
    }
}
