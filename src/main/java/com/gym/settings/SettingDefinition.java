package com.gym.settings;

import java.util.regex.Pattern;

public record SettingDefinition(
        String key,
        SettingGroup group,
        SettingTag tag,
        String defaultValue,
        Pattern pattern,
        int minLength,
        int maxLength) {

    public String labelKey() {
        return "settings.row." + key + ".label";
    }

    public String hintKey() {
        return "settings.row." + key + ".hint";
    }

    public String rangeKey() {
        return "settings.row." + key + ".range";
    }

    public String normalize(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.length() < minLength) {
            throw new IllegalArgumentException("settings.error.tooShort");
        }
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException("settings.error.tooLong");
        }
        if (!pattern.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("settings.error.format");
        }
        return trimmed;
    }
}
