package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.M3Stylesheets;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.theme.M3Theme;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The one place that knows the current theme: it starts on the stored choice, it paints a scene
 * with that theme before the scene is shown, and a later pick repaints the scene that is already
 * up instead of waiting for a restart.
 *
 * <p>The paint check reads the pixels the CSS engine produced, not the stylesheet list: a region
 * styled by {@code theme/app.css} must come out in the theme's surface colour, which only holds
 * when the generated theme stylesheet parsed and its look-ups resolved.
 */
class ThemeManagerTest {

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
    void startsOnTheStoredChoiceAndOnTheDefaultWhenNothingIsStored() throws Exception {
        Path file = temp.resolve("installed.properties");
        ThemePreferences store = new ThemePreferences(file);
        assertTrue(store.save(AppTheme.DARK));

        fx(() -> {
            ThemeManager.install(store);
            assertEquals(AppTheme.DARK, ThemeManager.current());
            assertTrue(M3Stylesheets.getLatestTheme().dark(),
                    "the stored theme is the latest applied one, which is what controls read");
            return null;
        });

        fx(() -> {
            ThemeManager.install(new ThemePreferences(temp.resolve("empty.properties")));
            assertEquals(AppTheme.DEFAULT, ThemeManager.current());
            assertEquals(AppTheme.LIGHT, ThemeManager.current());
            return null;
        });
    }

    @Test
    void paintsTheSceneAndRepaintsItWhenTheThemeChanges() throws Exception {
        Path file = temp.resolve("switching.properties");
        ThemePreferences store = new ThemePreferences(file);

        fx(() -> {
            ThemeManager.install(store);
            Pane root = new Pane();
            Region page = new Region();
            page.getStyleClass().add("dashboard-root");
            root.getChildren().add(page);
            Scene scene = new Scene(root, 400, 300);
            root.getStylesheets().add(
                    ThemeManagerTest.class.getResource("/theme/app.css").toExternalForm());

            ThemeManager.applyTo(scene);
            root.applyCss();

            assertEquals(AppTheme.LIGHT.resolve().get(ColorRole.SURFACE), fillOf(page),
                    "the first paint is the light theme, which is what a fresh install shows");
            assertEquals(AppTheme.LIGHT.resolve().get(ColorRole.SURFACE), scene.getFill(),
                    "the window itself is painted too, so no frame shows the wrong surface");
            M3Theme applied = M3Stylesheets.getTheme(scene);
            assertNotNull(applied, "the scene carries the generated theme stylesheet");
            assertFalse(applied.dark());

            ThemeManager.select(AppTheme.DARK);
            root.applyCss();

            assertEquals(AppTheme.DARK.resolve().get(ColorRole.SURFACE), fillOf(page),
                    "a pick repaints the screen that is already up");
            assertEquals(AppTheme.DARK.resolve().get(ColorRole.SURFACE), scene.getFill());
            assertTrue(M3Stylesheets.getTheme(scene).dark());
            return null;
        });

        awaitFileContaining(file, "appearance.theme=dark");
    }

    @Test
    void choosingTheThemeInForceChangesNothingAndStoresNothing() throws Exception {
        Path file = temp.resolve("unchanged.properties");
        ThemePreferences store = new ThemePreferences(file);

        fx(() -> {
            ThemeManager.install(store);
            ThemeManager.select(ThemeManager.current());
            return null;
        });

        Thread.sleep(300);
        assertTrue(Files.notExists(file), "an unchanged choice is not a change to store");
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

    /** The resolved background fill of a region, or {@code null} when it paints none. */
    private static Color fillOf(Region region) {
        if (region.getBackground() == null || region.getBackground().getFills().isEmpty()) {
            return null;
        }
        return region.getBackground().getFills().get(0).getFill() instanceof Color color
                ? color : null;
    }
}
