package com.gym.ui;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;

/**
 * Where the chosen theme is remembered between runs.
 *
 * <p>One property in one small file, under the user's home directory
 * ({@code ~/.gym-os/preferences.properties}) so it survives a rebuild of the working directory
 * and does not depend on where the app was started from; {@code -Dgym.preferences=<path>}
 * points it somewhere else for a portable run and for tests.
 *
 * <p>Reading never throws. A missing file, an unreadable file and an id this build does not
 * know all answer {@link AppTheme#DEFAULT}, because a preference is not worth a failed launch;
 * the reason goes to stderr so a wrong answer is traceable rather than silent. Writing reports
 * failure as {@code false} and leaves the app running on the theme already applied — the user
 * keeps the theme they picked for this session and only the next launch falls back.
 */
public final class ThemePreferences {

    /** Property key of the stored theme id. */
    public static final String THEME_KEY = "appearance.theme";

    /** System property that points the store at another file. */
    public static final String FILE_PROPERTY = "gym.preferences";

    /** File name inside the app's home directory. */
    private static final String FILE_NAME = "preferences.properties";

    /** Home-relative folder the store lives in. */
    private static final String HOME_FOLDER = ".gym-os";

    private final Path file;

    /**
     * Creates a store backed by one file.
     *
     * @param file the properties file; {@code null} makes every read the default and every write
     *     a no-op, which is what a headless test wants
     */
    public ThemePreferences(Path file) {
        this.file = file;
    }

    /** The store the application uses: {@code -Dgym.preferences}, else the home directory. */
    public static ThemePreferences defaultStore() {
        return new ThemePreferences(defaultFile());
    }

    /**
     * The file {@link #defaultStore()} reads and writes: the {@code gym.preferences} system
     * property when set, otherwise {@code ~/.gym-os/preferences.properties}.
     */
    public static Path defaultFile() {
        String override = System.getProperty(FILE_PROPERTY);
        if (override != null && !override.isBlank()) {
            return Path.of(override.trim());
        }
        return Path.of(System.getProperty("user.home", "."), HOME_FOLDER, FILE_NAME);
    }

    /** The file this store reads and writes ({@code null} for an in-memory store). */
    public Path file() {
        return file;
    }

    /**
     * The stored theme, or {@link AppTheme#DEFAULT} when there is nothing usable to read.
     *
     * @return the theme the app should open with
     */
    public AppTheme load() {
        if (file == null || Files.notExists(file)) {
            return AppTheme.DEFAULT;
        }
        Properties stored = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            stored.load(in);
        } catch (IOException unreadable) {
            System.err.println("[theme] could not read " + file + ": " + unreadable);
            return AppTheme.DEFAULT;
        } catch (IllegalArgumentException malformed) {
            System.err.println("[theme] " + file + " is not a valid properties file: " + malformed);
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

    /**
     * Stores the chosen theme, keeping any other property already in the file.
     *
     * @param theme the theme to remember
     * @return {@code true} when the file now holds the choice; {@code false} when it could not be
     *     written (the caller keeps running on the theme already applied)
     */
    public boolean save(AppTheme theme) {
        if (file == null || theme == null) {
            return false;
        }
        Properties values = new Properties();
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                values.load(in);
            } catch (IOException | IllegalArgumentException ignored) {
                // A damaged file is replaced by a good one rather than blocking the save.
            }
        }
        values.setProperty(THEME_KEY, theme.id());
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (OutputStream out = Files.newOutputStream(file)) {
                values.store(out, "GYM-OS preferences — written by Settings, safe to edit");
            }
            return true;
        } catch (IOException failure) {
            System.err.println("[theme] could not save " + file + ": " + failure);
            return false;
        }
    }
}
