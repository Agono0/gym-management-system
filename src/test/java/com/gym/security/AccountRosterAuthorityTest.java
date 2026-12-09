package com.gym.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.AdministratorDao;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AccountRosterAuthorityTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-account-roster-test");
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

    @AfterEach
    void signOut() {
        SessionContext.signedOut();
    }

    private static int rank(StaffRole role) {
        return switch (role) {
            case STAFF -> 1;
            case MANAGER -> 2;
            case ADMIN -> 3;
        };
    }

    private static Administrator account(StaffRole role, String username) throws Exception {
        SessionContext.signedIn("provisioning", StaffRole.ADMIN);
        Administrator admin = new Administrator(0, "Test " + role, username,
                Passwords.hash("Passw0rd!".toCharArray()), role, "01000000001", "",
                true, LocalDate.now().toString());
        return new AdministratorDao().insert(admin);
    }

    @Test
    void everyOperatorRoleAgainstEveryAccountRole() {
        for (StaffRole operator : StaffRole.values()) {
            for (StaffRole target : StaffRole.values()) {
                SessionContext.signedIn(1, "operator", operator);
                assertEquals(rank(operator) > rank(target), Permissions.mayActOnAccount(2, target),
                        operator + " acting on a " + target + " account");
            }
        }
    }

    @Test
    void nobodyActsOnTheAccountTheyAreSignedInWith() {
        for (StaffRole role : StaffRole.values()) {
            SessionContext.signedIn(7, "operator", role);
            assertFalse(Permissions.mayActOnAccount(7, StaffRole.STAFF), role + " on their own account");
        }
    }

    @Test
    void aManagerIsTurnedAwayFromAnAdminsAccount() throws Exception {
        Administrator admin = account(StaffRole.ADMIN, "roster_admin");
        Administrator manager = account(StaffRole.MANAGER, "roster_manager");
        SessionContext.signedIn(manager.getId(), "manager", StaffRole.MANAGER);

        assertFalse(Permissions.mayActOnAccount(admin.getId(), StaffRole.ADMIN));
        ValidationException refusedUpdate = assertThrows(ValidationException.class,
                () -> new AdministratorDao().update(admin));
        assertTrue(refusedUpdate.getMessage().startsWith("Refused"), refusedUpdate.getMessage());
        ValidationException refusedDelete = assertThrows(ValidationException.class,
                () -> new AdministratorDao().delete(admin.getId()));
        assertTrue(refusedDelete.getMessage().startsWith("Refused"), refusedDelete.getMessage());
        assertTrue(new AdministratorDao().findById(admin.getId()) != null,
                "the admin account is still there");
    }

    @Test
    void aManagerStillChangesAStaffAccount() throws Exception {
        Administrator manager = account(StaffRole.MANAGER, "roster_manager_two");
        Administrator staff = account(StaffRole.STAFF, "roster_staff");
        SessionContext.signedIn(manager.getId(), "manager", StaffRole.MANAGER);

        assertTrue(Permissions.mayActOnAccount(staff.getId(), StaffRole.STAFF));
        staff.setFullName("Renamed By Manager");
        new AdministratorDao().update(staff);
        assertEquals("Renamed By Manager",
                new AdministratorDao().findById(staff.getId()).getFullName());
    }

    @Test
    void anAdminIsTurnedAwayFromTheirOwnAccountAndNotFromAManagers() throws Exception {
        Administrator admin = account(StaffRole.ADMIN, "roster_admin_two");
        Administrator manager = account(StaffRole.MANAGER, "roster_manager_three");
        SessionContext.signedIn(admin.getId(), "admin", StaffRole.ADMIN);

        assertFalse(Permissions.mayActOnAccount(admin.getId(), StaffRole.ADMIN));
        assertThrows(ValidationException.class, () -> new AdministratorDao().update(admin));
        assertThrows(ValidationException.class, () -> new AdministratorDao().delete(admin.getId()));

        assertTrue(Permissions.mayActOnAccount(manager.getId(), StaffRole.MANAGER));
        manager.setFullName("Renamed By Admin");
        new AdministratorDao().update(manager);
        assertEquals("Renamed By Admin",
                new AdministratorDao().findById(manager.getId()).getFullName());
    }

    @Test
    void aManagerCannotOpenAnAdminAccount() throws Exception {
        Administrator manager = account(StaffRole.MANAGER, "roster_manager_four");
        SessionContext.signedIn(manager.getId(), "manager", StaffRole.MANAGER);

        Administrator attempt = new Administrator(0, "Sneaky Admin", "sneaky_admin",
                Passwords.hash("Passw0rd!".toCharArray()), StaffRole.ADMIN, "01000000002", "",
                true, LocalDate.now().toString());
        ValidationException refused = assertThrows(ValidationException.class,
                () -> new AdministratorDao().insert(attempt));
        assertTrue(refused.getMessage().startsWith("Refused"), refused.getMessage());
        assertTrue(new AdministratorDao().findByUsername("sneaky_admin") == null,
                "no admin account was opened");
    }
}
