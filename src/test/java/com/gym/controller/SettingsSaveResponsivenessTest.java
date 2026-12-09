package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.model.StaffRole;
import com.gym.settings.SettingsRegistry;
import com.gym.settings.SettingsService;
import com.gym.ui.I18n;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.textfield.M3TextField;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.control.Label;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Saving a setting must never hold the FX thread: the window has to keep answering while the
 * write waits, and a write that fails has to say so.
 *
 * <p>The save used to run on the FX thread itself ({@code SettingsController.store} called
 * {@link SettingsService#set} directly), so a database that was locked - a second copy of the app,
 * a backup, an antivirus scan - froze the whole window for as long as the write waited and then
 * for SQLite's own busy timeout. This test holds the database's write lock from another connection,
 * presses the row's own Save button the way an admin presses it, and times the click.
 *
 * <p>What it proves: the click returns while the write is still waiting for the lock, the FX thread
 * answers a round trip in the meantime, and the value lands once the lock is released.
 */
class SettingsSaveResponsivenessTest {

    /** How long another connection holds the write lock: long enough to measure, short enough to wait out. */
    private static final long LOCK_HOLD_MS = 1200;

    /** A click that blocks longer than this held the window: a healthy submit returns in a few ms. */
    private static final long FX_BLOCK_LIMIT_MS = 400;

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
        databaseFile = Files.createTempFile("settings-responsive-", ".db");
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
    void aLockedDatabaseDoesNotFreezeTheWindowWhileTheSaveWaits() throws Exception {
        SettingsController screen = onFx(SettingsController::new);
        M3TextField field = awaitField(screen, SettingsRegistry.RECEIPT_PREFIX);
        M3Button save = onFx(() -> screen.saveButtonFor(SettingsRegistry.RECEIPT_PREFIX));
        assertNotNull(save, "an admin gets a save button on the receipt prefix row");

        // Another connection takes the database's write lock and holds it, the way a second
        // writer does. The settings write has to wait for it, which is the whole point.
        CountDownLatch locked = new CountDownLatch(1);
        AtomicReference<Exception> holderFailure = new AtomicReference<>();
        Thread holder = new Thread(() -> {
            try (Connection conn = DriverManager.getConnection(DatabaseConnection.getDbUrl())) {
                conn.setAutoCommit(false);
                try (Statement insert = conn.createStatement()) {
                    insert.executeUpdate("INSERT INTO app_setting (key, value, updated_by, updated_at)"
                            + " VALUES ('test.lock', '1', 'test', 'test')");
                }
                locked.countDown();
                Thread.sleep(LOCK_HOLD_MS);
                conn.rollback();
            } catch (Exception failure) {
                holderFailure.set(failure);
                locked.countDown();
            }
        }, "settings-lock-holder");
        holder.start();
        assertTrue(locked.await(10, TimeUnit.SECONDS), "the lock holder never took the lock");

        // The click, timed. This is the operator's experience of pressing Save.
        long clickStart = System.nanoTime();
        onFx(() -> {
            field.setText("INV");
            save.activate();
            return null;
        });
        long clickMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - clickStart);

        // Still holding the lock: the window must answer a plain round trip right now.
        long heartbeatStart = System.nanoTime();
        onFx(() -> null);
        long heartbeatMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - heartbeatStart);

        holder.join(TimeUnit.SECONDS.toMillis(30));
        assertTrue(holderFailure.get() == null,
                "the lock holder failed: " + holderFailure.get());

        System.out.println("[settings] Save click returned in " + clickMs
                + " ms while the database was locked; FX round trip " + heartbeatMs + " ms");
        assertTrue(clickMs < FX_BLOCK_LIMIT_MS,
                "pressing Save held the FX thread for " + clickMs + " ms while the database was"
                        + " locked (limit " + FX_BLOCK_LIMIT_MS + " ms). The write belongs on"
                        + " Data.submit, not on the FX thread.");
        assertTrue(heartbeatMs < FX_BLOCK_LIMIT_MS,
                "the FX thread took " + heartbeatMs + " ms to answer while a save was in flight");

        // And the save itself still lands once the lock is gone.
        awaitTrue(() -> {
            try {
                return "INV".equals(storedValue(SettingsRegistry.RECEIPT_PREFIX));
            } catch (Exception e) {
                return false;
            }
        }, 10, "the value the admin typed was never written");
        assertEquals("INV", storedValue(SettingsRegistry.RECEIPT_PREFIX));
    }

    @Test
    void aSaveThatFailsTellsTheOperatorAndLeavesTheRowUsable() throws Exception {
        SettingsController screen = onFx(SettingsController::new);
        M3TextField field = awaitField(screen, SettingsRegistry.RECEIPT_PREFIX);
        M3Button save = onFx(() -> screen.saveButtonFor(SettingsRegistry.RECEIPT_PREFIX));

        // A write that cannot succeed: the table the setting lives in is gone.
        try (Connection conn = DatabaseConnection.getConnection();
                Statement drop = conn.createStatement()) {
            drop.executeUpdate("DROP TABLE app_setting");
        }

        long clickStart = System.nanoTime();
        onFx(() -> {
            field.setText("INV");
            save.activate();
            return null;
        });
        long clickMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - clickStart);
        assertTrue(clickMs < FX_BLOCK_LIMIT_MS,
                "a failing save held the FX thread for " + clickMs + " ms");

        // The refusal is answered on the screen's feedback surface. With no shell in this test
        // that is the overlay's own bounded toast inside the page, so the strip is looked up after
        // the press: the bar does not exist until it has something to say.
        awaitTrue(() -> {
            try {
                io.m3fx.controls.status.M3StatusStrip strip = onFx(
                        () -> (io.m3fx.controls.status.M3StatusStrip)
                                screen.getRoot().lookup(".m3-status-strip"));
                return strip != null
                        && I18n.tr("settings.error.database").equals(strip.getMessage());
            } catch (Exception notYet) {
                return false;
            }
        }, 10, "the failed save said nothing on the screen's feedback surface");
        assertTrue(onFx(field::isError), "the refused field must be marked");
        assertFalse(onFx(save::isDisabled), "the save button must come back so it can be tried again");
    }

    @Test
    void openingTheScreenDoesNotWaitOnALockedDatabase() throws Exception {
        // A write transaction that has taken the database's exclusive lock: another copy of the
        // app committing a batch, or a backup tool. Nothing can read while it holds it.
        CountDownLatch locked = new CountDownLatch(1);
        AtomicReference<Exception> holderFailure = new AtomicReference<>();
        Thread holder = new Thread(() -> {
            try (Connection conn = DriverManager.getConnection(DatabaseConnection.getDbUrl())) {
                try (Statement exclusive = conn.createStatement()) {
                    exclusive.execute("BEGIN EXCLUSIVE");
                    exclusive.executeUpdate("INSERT INTO app_setting (key, value, updated_by, updated_at)"
                            + " VALUES ('test.lock', '1', 'test', 'test')");
                }
                locked.countDown();
                Thread.sleep(LOCK_HOLD_MS);
                try (Statement rollback = conn.createStatement()) {
                    rollback.execute("ROLLBACK");
                }
            } catch (Exception failure) {
                holderFailure.set(failure);
                locked.countDown();
            }
        }, "settings-exclusive-holder");
        holder.start();
        assertTrue(locked.await(10, TimeUnit.SECONDS), "the lock holder never took the lock");

        // Opening the screen: the rows read stored values, and a read that waits must not wait
        // here. This used to run on the FX thread inside the controller's constructor.
        long openStart = System.nanoTime();
        SettingsController screen = onFx(SettingsController::new);
        long openMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - openStart);

        holder.join(TimeUnit.SECONDS.toMillis(30));
        assertTrue(holderFailure.get() == null, "the lock holder failed: " + holderFailure.get());
        System.out.println("[settings] opening the screen took " + openMs
                + " ms while the database was locked exclusively");
        assertTrue(openMs < FX_BLOCK_LIMIT_MS,
                "opening the settings screen held the FX thread for " + openMs + " ms while the"
                        + " database was locked (limit " + FX_BLOCK_LIMIT_MS + " ms)");

        awaitField(screen, SettingsRegistry.RECEIPT_PREFIX);
    }

    /** The value field of a row, once the screen's background read has drawn the rows. */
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

    private static String storedValue(String key) throws Exception {
        try (Connection conn = DatabaseConnection.getConnection();
                java.sql.PreparedStatement select = conn.prepareStatement(
                        "SELECT value FROM app_setting WHERE key = ?")) {
            select.setString(1, key);
            try (java.sql.ResultSet row = select.executeQuery()) {
                return row.next() ? row.getString(1) : null;
            }
        }
    }

    /** Polls a condition on the FX thread until it holds, or fails after the given seconds. */
    private static void awaitTrue(BooleanSupplier condition, int seconds, String message)
            throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(25);
        }
        assertTrue(condition.getAsBoolean(), message);
    }

    private static Object readField(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException problem) {
            throw new AssertionError("SettingsController has no readable field " + name, problem);
        }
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
}
