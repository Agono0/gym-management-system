package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.ui.AppTheme;
import com.gym.ui.I18n;
import com.gym.ui.ThemeManager;
import com.gym.ui.ThemePreferences;
import com.gym.ui.UiKit;
import io.m3fx.controls.selection.M3RadioButton;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Settings screen is the user's way into the theme catalogue: it shows the theme in force,
 * a pick changes the theme for the whole app, and the same screen follows a change made
 * anywhere else (the shell's quick switch) instead of keeping its own answer.
 */
class SettingsControllerTest {

    @TempDir
    Path temp;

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

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
    }

    @Test
    void showsTheThemeInForceAndSwitchesItBothWays() throws Exception {
        Path file = temp.resolve("settings.properties");
        ThemePreferences store = new ThemePreferences(file);

        fx(() -> {
            ThemeManager.install(store);
            SettingsController controller = new SettingsController();
            Parent root = controller.getRoot();
            assertNotNull(root, "settings.fxml loads through the screen's own controller");

            M3RadioButton light = radio(root, "rbThemeLight");
            M3RadioButton dark = radio(root, "rbThemeDark");
            Label state = (Label) UiKit.findById(root, "lblThemeState");
            assertNotNull(state, "the screen names the theme in force");

            assertTrue(light.isSelected(), "a fresh install opens on the light theme");
            assertFalse(dark.isSelected());
            assertEquals(I18n.tr("settings.appearance.current", AppTheme.LIGHT.displayName()),
                    state.getText());

            // The click path: selecting a radio is the only thing this screen does to change it.
            dark.setSelected(true);
            assertEquals(AppTheme.DARK, ThemeManager.current());
            assertEquals(I18n.tr("settings.appearance.current", AppTheme.DARK.displayName()),
                    state.getText());

            // The other path: the shell's quick switch changes the theme, this screen follows.
            ThemeManager.select(AppTheme.LIGHT);
            assertTrue(light.isSelected(), "the screen follows a change made outside it");
            assertFalse(dark.isSelected());
            return null;
        });

        awaitFileContaining(file, "appearance.theme=light");
    }

    @Test
    void opensOnTheStoredTheme() throws Exception {
        Path file = temp.resolve("stored.properties");
        ThemePreferences store = new ThemePreferences(file);
        assertTrue(store.save(AppTheme.DARK));

        fx(() -> {
            ThemeManager.install(store);
            Parent root = new SettingsController().getRoot();
            assertTrue(radio(root, "rbThemeDark").isSelected(), "the stored choice is the one shown");
            assertFalse(radio(root, "rbThemeLight").isSelected());
            return null;
        });
    }

    /** The radio button with the given id, or a failure that names what is missing. */
    private static M3RadioButton radio(Parent root, String id) {
        Object found = UiKit.findById(root, id);
        assertNotNull(found, "settings.fxml has no node with fx:id " + id);
        assertTrue(found instanceof M3RadioButton, id + " is a " + found.getClass().getSimpleName());
        return (M3RadioButton) found;
    }

    /** Polls the preference file until it holds the expected line, or fails after five seconds. */
    private static void awaitFileContaining(Path file, String expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (Files.exists(file)
                    && Files.readString(file, StandardCharsets.UTF_8).contains(expected)) {
                return;
            }
            Thread.sleep(50);
        }
        assertTrue(Files.exists(file), "the choice was never stored in " + file);
        assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains(expected),
                "the stored file does not hold " + expected + ": "
                        + Files.readString(file, StandardCharsets.UTF_8));
    }
}
