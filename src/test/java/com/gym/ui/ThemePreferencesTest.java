package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What the preferences file promises: the stored choice comes back, and anything unusable falls
 * back to the default instead of failing a launch.
 *
 * <p>Each case is one way a real file goes wrong: absent on a first run, damaged by a half
 * finished write, holding an id a newer build wrote, or holding another setting that this save
 * must not throw away.
 */
class ThemePreferencesTest {

    @TempDir
    Path temp;

    @Test
    void remembersTheChoiceItWasGiven() {
        Path file = temp.resolve("prefs.properties");
        ThemePreferences store = new ThemePreferences(file);
        assertEquals(AppTheme.DEFAULT, store.load(), "nothing stored yet");

        assertTrue(store.save(AppTheme.DARK));
        assertEquals(AppTheme.DARK, store.load());

        assertTrue(store.save(AppTheme.LIGHT));
        assertEquals(AppTheme.LIGHT, new ThemePreferences(file).load(), "a fresh reader agrees");
    }

    @Test
    void createsTheFolderItNeeds() {
        Path file = temp.resolve("nested").resolve("deeper").resolve("preferences.properties");
        assertTrue(new ThemePreferences(file).save(AppTheme.DARK));
        assertTrue(Files.exists(file), "the save creates the parent folders");
    }

    @Test
    void keepsSettingsItDidNotWrite() throws IOException {
        Path file = temp.resolve("prefs.properties");
        Files.writeString(file, "appearance.theme=dark\nother.setting=kept\n", StandardCharsets.UTF_8);

        assertTrue(new ThemePreferences(file).save(AppTheme.LIGHT));

        String saved = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(saved.contains("other.setting=kept"), "a foreign key survives: " + saved);
        assertTrue(saved.contains(ThemePreferences.THEME_KEY + "=light"), saved);
    }

    @Test
    void fallsBackToTheDefaultOnAnUnknownTheme() throws IOException {
        Path file = temp.resolve("prefs.properties");
        Files.writeString(file, ThemePreferences.THEME_KEY + "=ultraviolet\n", StandardCharsets.UTF_8);
        assertEquals(AppTheme.DEFAULT, new ThemePreferences(file).load());
    }

    @Test
    void fallsBackToTheDefaultOnADamagedFile() throws IOException {
        Path file = temp.resolve("prefs.properties");
        Files.writeString(file, "broken=" + "\\" + "u00zz\n", StandardCharsets.UTF_8);
        assertEquals(AppTheme.DEFAULT, new ThemePreferences(file).load());
    }

    @Test
    void aStoreWithNoFileIsAlwaysTheDefault() {
        ThemePreferences store = new ThemePreferences(null);
        assertEquals(AppTheme.DEFAULT, store.load());
        assertFalse(store.save(AppTheme.DARK), "an in-memory store reports it stored nothing");
    }

    @Test
    void theDefaultFileFollowsTheSystemPropertyWhenSet() {
        String original = System.getProperty(ThemePreferences.FILE_PROPERTY);
        try {
            System.setProperty(ThemePreferences.FILE_PROPERTY,
                    temp.resolve("custom.properties").toString());
            assertEquals(temp.resolve("custom.properties"), ThemePreferences.defaultFile());
            System.clearProperty(ThemePreferences.FILE_PROPERTY);
            assertTrue(ThemePreferences.defaultFile().endsWith(
                    Path.of(".gym-os", "preferences.properties")),
                    "without the property the store lives in the home folder: "
                            + ThemePreferences.defaultFile());
        } finally {
            if (original == null) {
                System.clearProperty(ThemePreferences.FILE_PROPERTY);
            } else {
                System.setProperty(ThemePreferences.FILE_PROPERTY, original);
            }
        }
    }
}
