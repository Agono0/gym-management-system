package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.ui.AppTheme;
import com.gym.ui.I18n;
import com.gym.ui.ThemeManager;
import com.gym.ui.ThemePreferences;
import io.m3fx.controls.selection.M3RadioButton;
import java.lang.reflect.Field;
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

            M3RadioButton light = radio(controller, "rbThemeLight");
            M3RadioButton dark = radio(controller, "rbThemeDark");
            Label state = (Label) field(controller, "lblThemeState");
            assertNotNull(state, "the screen names the theme in force");

            assertTrue(light.isSelected(), "a fresh install opens on the light theme");
            assertFalse(dark.isSelected());
            assertEquals(I18n.tr("settings.appearance.current", AppTheme.LIGHT.displayName()),
                    state.getText());

            dark.setSelected(true);
            assertEquals(AppTheme.DARK, ThemeManager.current());
            assertEquals(I18n.tr("settings.appearance.current", AppTheme.DARK.displayName()),
                    state.getText());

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
            SettingsController controller = new SettingsController();
            assertNotNull(controller.getRoot(), "settings.fxml loads");
            assertTrue(radio(controller, "rbThemeDark").isSelected(),
                    "the stored choice is the one shown");
            assertFalse(radio(controller, "rbThemeLight").isSelected());
            return null;
        });
    }

    private static M3RadioButton radio(SettingsController controller, String name) {
        Object found = field(controller, name);
        assertNotNull(found, "settings.fxml injected no " + name);
        assertTrue(found instanceof M3RadioButton, name + " is a " + found.getClass().getSimpleName());
        return (M3RadioButton) found;
    }

    private static Object field(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException problem) {
            throw new AssertionError("SettingsController has no readable field " + name, problem);
        }
    }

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
