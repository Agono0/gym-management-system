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

public final class ThemeManager {

    private static final ReadOnlyObjectWrapper<AppTheme> current =
            new ReadOnlyObjectWrapper<>(AppTheme.DEFAULT);

    private static final ReadOnlyObjectWrapper<ThemePalette> palette =
            new ReadOnlyObjectWrapper<>(ThemePalette.DEFAULT);

    private static final Map<Scene, Boolean> painted =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final ExecutorService SAVER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "gym-theme-preferences");
        thread.setDaemon(true);
        return thread;
    });

    private static ThemePreferences preferences = ThemePreferences.defaultStore();

    private ThemeManager() {
    }

    public static synchronized void install(ThemePreferences store) {
        preferences = store == null ? ThemePreferences.defaultStore() : store;
        AppTheme stored = preferences.load();
        palette.set(preferences.loadPalette());
        current.set(stored);
        M3Stylesheets.setLatestTheme(stored.resolve());
    }

    public static AppTheme current() {
        return current.get();
    }

    public static ReadOnlyObjectProperty<AppTheme> currentThemeProperty() {
        return current.getReadOnlyProperty();
    }

    public static ThemePalette palette() {
        return palette.get();
    }

    public static ReadOnlyObjectProperty<ThemePalette> currentPaletteProperty() {
        return palette.getReadOnlyProperty();
    }

    public static M3Theme resolved() {
        return current.get().resolve();
    }

    public static void applyTo(Scene scene) {
        if (scene == null) {
            return;
        }
        painted.put(scene, Boolean.TRUE);
        M3Stylesheets.applyTo(scene, resolved());
    }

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

    public static void selectPalette(ThemePalette palette) {
        if (palette == null) {
            return;
        }
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> selectPalette(palette));
            return;
        }
        boolean changed = !palette.id().equals(ThemeManager.palette.get().id())
                || !palette.seedHex().equals(ThemeManager.palette.get().seedHex());
        ThemeManager.palette.set(palette);
        M3Theme resolved = current.get().resolve();
        M3Stylesheets.setLatestTheme(resolved);
        for (Scene scene : liveScenes()) {
            M3Stylesheets.applyTo(scene, resolved);
        }
        if (changed) {
            SAVER.submit(() -> preferences.savePalette(palette));
        }
    }

    private static List<Scene> liveScenes() {
        synchronized (painted) {
            return new ArrayList<>(painted.keySet());
        }
    }
}
