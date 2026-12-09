package com.gym.settings;

import java.util.regex.Pattern;

/**
 * One stored setting: its key, where it sits on the screen, how dangerous it is, the value it has
 * when nothing is stored, and what a stored value is allowed to look like.
 *
 * <p>{@link #defaultValue()} is the value the app used before this table existed, so an empty table
 * means the app behaves exactly as it did and adding a key never needs a migration row.
 *
 * @param key the stored key, also the bundle key stem for its label and hint
 * @param group the section it appears in
 * @param tag how much saving it can change
 * @param defaultValue the value in force when the table holds no row for this key
 * @param pattern what a stored value must match
 * @param minLength the shortest acceptable value
 * @param maxLength the longest acceptable value
 * @param formatErrorKey the bundle key of the sentence a value that misses {@code pattern} is
 *     refused with; a setting whose shape has a name of its own says that name here
 */
public record SettingDefinition(
        String key,
        SettingGroup group,
        SettingTag tag,
        String defaultValue,
        Pattern pattern,
        int minLength,
        int maxLength,
        String formatErrorKey) {

    /** A setting refused with the generic format sentence. */
    public SettingDefinition(String key, SettingGroup group, SettingTag tag, String defaultValue,
                             Pattern pattern, int minLength, int maxLength) {
        this(key, group, tag, defaultValue, pattern, minLength, maxLength,
                "settings.error.format");
    }

    /** The bundle key of this setting's label. */
    public String labelKey() {
        return "settings.row." + key + ".label";
    }

    /** The bundle key of the one-line explanation under the label. */
    public String hintKey() {
        return "settings.row." + key + ".hint";
    }

    /** The bundle key of the range hint the row shows beside its value. */
    public String rangeKey() {
        return "settings.row." + key + ".range";
    }

    /**
     * Checks a candidate value against this definition.
     *
     * @param value the raw text an admin typed
     * @return the trimmed value to store
     * @throws IllegalArgumentException when the value is not acceptable, with the reason in the
     *     message so the screen can show it
     */
    public String normalize(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.length() < minLength) {
            throw new IllegalArgumentException("settings.error.tooShort");
        }
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException("settings.error.tooLong");
        }
        if (!pattern.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(formatErrorKey);
        }
        return trimmed;
    }
}
