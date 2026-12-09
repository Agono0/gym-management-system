package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.PaymentDao;
import com.gym.model.StaffRole;
import com.gym.settings.SettingsRegistry;
import com.gym.settings.SettingsService;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import io.m3fx.controls.textfield.M3TextField;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The settings screen's save path, driven the way an admin drives it.
 *
 * <p>A screen whose Save has never been pressed is a screen, not a feature. This test types into
 * the same field an admin types into and activates the same button, then reads the result two ways:
 * the row in {@code app_setting} with the operator recorded on it, and the app's own reader - the
 * receipt number the register would issue next - changing to match. The value is put back before
 * the test ends, so nothing downstream can inherit it.
 */
class SettingsScreenSaveTest {

    private Path databaseFile;

    @BeforeAll
    static void startToolkit() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
    }

    @BeforeEach
    void freshDatabase() throws Exception {
        databaseFile = Files.createTempFile("settings-screen-", ".db");
        DatabaseConnection.setDbUrl("jdbc:sqlite:" + databaseFile);
        DatabaseConnection.initializeDatabase();
        SettingsService.get().reload();
        SessionContext.signedIn("Nour El-Sayed", StaffRole.ADMIN);
    }

    @AfterEach
    void dropDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        SettingsService.get().reload();
        Files.deleteIfExists(databaseFile);
    }

    @Test
    void savingARowWritesItAndTheAppReadsIt() throws Exception {
        SettingsController screen = onFx(SettingsController::new);
        M3TextField field = awaitField(screen, SettingsRegistry.RECEIPT_PREFIX);
        assertNotNull(field, "the receipt prefix row must be on the screen");

        onFx(() -> {
            field.setText("INV");
            screen.saveButtonFor(SettingsRegistry.RECEIPT_PREFIX).activate();
            return null;
        });

        // The save runs on Data.submit's background thread, so the press returns before the row
        // is written: wait for the write itself, then read it.
        awaitStoredValue(SettingsRegistry.RECEIPT_PREFIX, "INV");
        assertEquals("INV", storedValue(SettingsRegistry.RECEIPT_PREFIX),
                "the row must carry the value the admin typed");
        assertEquals("Nour El-Sayed", storedBy(SettingsRegistry.RECEIPT_PREFIX),
                "the row must record who saved it");
        assertEquals("INV-1001", PaymentDao.nextReceiptNumber(List.of()),
                "the register must number with the new prefix, not the old one");

        // Put it back the way the app shipped, so a later reader cannot inherit a test value.
        SettingsService.get().set(SettingsRegistry.RECEIPT_PREFIX,
                SettingsRegistry.DEFAULT_RECEIPT_PREFIX, StaffRole.ADMIN);
        assertEquals("REC-1001", PaymentDao.nextReceiptNumber(List.of()));
    }

    @Test
    void aManagerHasNoSaveToPressAndNothingIsWritten() throws Exception {
        SessionContext.signedIn("Mona Farid", StaffRole.MANAGER);
        SettingsController screen = onFx(SettingsController::new);

        awaitField(screen, SettingsRegistry.RECEIPT_PREFIX);
        assertNull(onFx(() -> screen.saveButtonFor(SettingsRegistry.RECEIPT_PREFIX)),
                "a manager gets no save button to press");
        assertTrue(onFx(() -> screen.valueFieldFor(SettingsRegistry.RECEIPT_PREFIX).isDisabled()),
                "and the value is shown, not edited");
        assertNull(storedValue(SettingsRegistry.RECEIPT_PREFIX),
                "nothing may be written to the table by a manager");
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(work.call());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
    }

    /**
     * The row's field, once the screen's background read has drawn the rows. The rows are built
     * from values read off the FX thread, so they arrive a moment after the controller exists.
     */
    private static M3TextField awaitField(SettingsController screen, String key) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            M3TextField found = onFx(() -> screen.valueFieldFor(key));
            if (found != null) {
                return found;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("the row for " + key + " never appeared on the settings screen");
    }

    /** Polls the row until it holds the expected value, or fails after ten seconds. */
    private static void awaitStoredValue(String key, String expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (expected.equals(storedValue(key))) {
                return;
            }
            Thread.sleep(25);
        }
        assertEquals(expected, storedValue(key), "the save never reached the table");
    }

    private static String storedValue(String key) throws Exception {
        return column(key, "value");
    }

    private static String storedBy(String key) throws Exception {
        return column(key, "updated_by");
    }

    private static String column(String key, String column) throws Exception {
        try (Connection conn = DatabaseConnection.getConnection();
                PreparedStatement select = conn.prepareStatement(
                        "SELECT " + column + " FROM app_setting WHERE key = ?")) {
            select.setString(1, key);
            try (ResultSet row = select.executeQuery()) {
                return row.next() ? row.getString(1) : null;
            }
        }
    }
}
