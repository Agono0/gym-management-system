package com.gym.ui;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;

public final class ThemePreferences {

    public static final String THEME_KEY = "appearance.theme";

    public static final String PALETTE_KEY = "appearance.palette";

    public static final String SEED_KEY = "appearance.seed";

    public static final String FILE_PROPERTY = "gym.preferences";

    private static final String FILE_NAME = "preferences.properties";

    private static final String HOME_FOLDER = ".gym-os";

    private final Path file;

    public ThemePreferences(Path file) {
        this.file = file;
    }

    public static ThemePreferences defaultStore() {
        return new ThemePreferences(defaultFile());
    }

    public static Path defaultFile() {
        String override = System.getProperty(FILE_PROPERTY);
        if (override != null && !override.isBlank()) {
            return Path.of(override.trim());
        }
        return Path.of(System.getProperty("user.home", "."), HOME_FOLDER, FILE_NAME);
    }

    public Path file() {
        return file;
    }

    public AppTheme load() {
        Properties stored = read();
        if (stored == null) {
            return AppTheme.DEFAULT;
        }
        String id = stored.getProperty(THEME_KEY);
        Optional<AppTheme> theme = AppTheme.byId(id);
        if (theme.isEmpty()) {
            if (id != null && !id.isBlank()) {
                System.err.println("[theme] unknown theme '" + id + "' in " + file
                        + " — opening in " + AppTheme.DEFAULT.id());
            }
            return AppTheme.DEFAULT;
        }
        return theme.get();
    }

    public ThemePalette loadPalette() {
        Properties stored = read();
        if (stored == null) {
            return ThemePalette.DEFAULT;
        }
        return ThemePalette.fromStored(
                stored.getProperty(PALETTE_KEY), stored.getProperty(SEED_KEY));
    }

    public boolean savePalette(ThemePalette palette) {
        if (file == null || palette == null) {
            return false;
        }
        Properties values = writable();
        values.setProperty(PALETTE_KEY, palette.id());
        values.setProperty(SEED_KEY, palette.seedHex());
        return write(values);
    }

    public boolean save(AppTheme theme) {
        if (file == null || theme == null) {
            return false;
        }
        Properties values = writable();
        values.setProperty(THEME_KEY, theme.id());
        return write(values);
    }

    private Properties read() {
        if (file == null || Files.notExists(file)) {
            return null;
        }
        Properties stored = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            stored.load(in);
        } catch (IOException unreadable) {
            System.err.println("[theme] could not read " + file + ": " + unreadable);
            return null;
        } catch (IllegalArgumentException malformed) {
            System.err.println("[theme] " + file + " is not a valid properties file: " + malformed);
            return null;
        }
        return stored;
    }

    private Properties writable() {
        Properties values = new Properties();
        if (file != null && Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                values.load(in);
            } catch (IOException | IllegalArgumentException ignored) {
            }
        }
        return values;
    }

    private boolean write(Properties values) {
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (OutputStream out = Files.newOutputStream(file)) {
                values.store(out, "GYM preferences — written by Settings, safe to edit");
            }
            return true;
        } catch (IOException failure) {
            System.err.println("[theme] could not save " + file + ": " + failure);
            return false;
        }
    }
}
