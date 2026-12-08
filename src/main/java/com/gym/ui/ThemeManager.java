package com.gym.ui;

import io.m3fx.controls.M3Stylesheets;
import io.m3fx.core.theme.M3Theme;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Scene;

/**
 * The one place that knows which {@link AppTheme} is in force, and the only code that paints it.
 *
 * <p>It holds a value, not a palette: the token values stay in the library, which resolves them
 * from the theme ({@link AppTheme#resolve()}) and writes them onto a scene through
 * {@link M3Stylesheets#applyTo(Scene, M3Theme)}. Switching is therefore one call that repaints
 * every node, not a stylesheet swap: this class owns no CSS, no colour and no component rule, so
 * it cannot drift from the theme the library generated.
 *
 * <p>Two rules make it the single source of truth:
 * <ul>
 *   <li>{@link #install(ThemePreferences)} runs once at startup, before the first control is
 *       built, so every control that resolves a colour in Java reads the theme the user picked
 *       ({@link UiKit#themeRole}) instead of a hardcoded default.</li>
 *   <li>Every other way of changing the theme (the Settings radios and the shell's quick switch)
 *       calls {@link #select(AppTheme)}, so the two controls can never disagree and the choice is
 *       always the one that gets stored.</li>
 * </ul>
 *
 * <p>Threading: {@link #select(AppTheme)} repaints live scenes, so it runs on the FX thread; a
 * call from another thread is re-posted there. Storing the choice is a small file write and runs
 * on one daemon thread, serialised, so a burst of clicks ends with the last choice on disk and
 * the FX thread never waits on the disk.
 */
public final class ThemeManager {

    /** The theme in force; listeners repaint whatever shows the current choice. */
    private static final ReadOnlyObjectWrapper<AppTheme> current =
            new ReadOnlyObjectWrapper<>(AppTheme.DEFAULT);

    /** Scenes this class painted, weakly held so a closed window is not kept alive. */
    private static final Map<Scene, Boolean> painted =
            Collections.synchronizedMap(new WeakHashMap<>());

    /** Serialises preference writes off the FX thread; one daemon thread, last choice wins. */
    private static final ExecutorService SAVER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "gym-theme-preferences");
        thread.setDaemon(true);
        return thread;
    });

    /** Where the choice is stored; replaced by {@link #install(ThemePreferences)}. */
    private static ThemePreferences preferences = ThemePreferences.defaultStore();

    private ThemeManager() {
    }

    /**
     * Reads the stored choice and makes it current. Call once, before the first control is
     * built: a control that resolves a theme role in Java reads the latest applied theme, so the
     * stored theme has to be in force before the screen tree exists.
     *
     * @param store the store to read from and later write to; {@code null} uses the default
     */
    public static synchronized void install(ThemePreferences store) {
        preferences = store == null ? ThemePreferences.defaultStore() : store;
        AppTheme stored = preferences.load();
        current.set(stored);
        M3Stylesheets.setLatestTheme(stored.resolve());
    }

    /** The theme in force. */
    public static AppTheme current() {
        return current.get();
    }

    /** Fires whenever the theme in force changes, so a control can show the current choice. */
    public static ReadOnlyObjectProperty<AppTheme> currentThemeProperty() {
        return current.getReadOnlyProperty();
    }

    /** The token values of the theme in force. */
    public static M3Theme resolved() {
        return current.get().resolve();
    }

    /**
     * Paints the theme in force onto a scene and remembers the scene, so a later
     * {@link #select(AppTheme)} repaints it too. Call it before the stage is shown: the first
     * frame the user sees must already be in the right theme.
     *
     * @param scene the scene to style; {@code null} is ignored
     */
    public static void applyTo(Scene scene) {
        if (scene == null) {
            return;
        }
        painted.put(scene, Boolean.TRUE);
        M3Stylesheets.applyTo(scene, resolved());
    }

    /**
     * Makes {@code theme} the theme in force: repaints every live scene, publishes it as the
     * latest theme for controls that resolve roles in Java, and stores it for the next launch.
     * A {@code null} or already-current theme is a no-op.
     *
     * @param theme the theme the user picked
     */
    public static void select(AppTheme theme) {
        if (theme == null) {
            return;
        }
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> select(theme));
            return;
        }
        boolean changed = theme != current.get();
        current.set(theme);
        M3Stylesheets.setLatestTheme(theme.resolve());
        for (Scene scene : liveScenes()) {
            M3Stylesheets.applyTo(scene, theme.resolve());
        }
        if (changed) {
            SAVER.submit(() -> preferences.save(theme));
        }
    }

    /** A copy of the painted scenes, safe to iterate while the map changes. */
    private static List<Scene> liveScenes() {
        synchronized (painted) {
            return new ArrayList<>(painted.keySet());
        }
    }
}
