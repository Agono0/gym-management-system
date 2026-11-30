package com.gym.cli;

import com.gym.dao.AdministratorDao;
import com.gym.exception.ValidationException;
import com.gym.model.Administrator;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import com.gym.util.Passwords;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Drives the real interactive CLI staff-add flow (FacilityAdminCliMenu > Staff &amp; Admin
 * Controls > option 1) with a scripted Scanner, and proves the account it persists is stored
 * hashed and signs in through the CLI authentication path.
 */
class CliStaffAddFlowTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-cli-add-test");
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
    void cliStaffAddStoresHashedPasswordAndSignsIn() throws Exception {
        CliSession session = new CliSession();
        session.setCurrentUser(new AdministratorDao().findByUsername("admin"));
        // Menu script: 1=Add, name, username, password, role 3=STAFF, Enter keeps default
        // email, Enter dismisses the pause, 0 backs out of the menu loop.
        String script = String.join("\n",
                "1", "New Staffer", "newbie", "secret99", "3", "", "", "0") + "\n";
        CliInput input = new CliInput(
                new Scanner(new ByteArrayInputStream(script.getBytes(StandardCharsets.UTF_8))));

        new FacilityAdminCliMenu(input, session).openStaffAdminMenu();

        AdministratorDao dao = new AdministratorDao();
        Administrator saved = dao.findByUsername("newbie");
        assertNotNull(saved, "the scripted add should persist the account");
        assertTrue(Passwords.isHashed(saved.getPasswordHash()),
                "CLI staff add must persist a PBKDF2 record, not the typed text");
        new GymRulesHelper().authenticate("newbie", "secret99");
        assertThrows(ValidationException.class,
                () -> new GymRulesHelper().authenticate("newbie", "wrong-pass"));
    }
}
