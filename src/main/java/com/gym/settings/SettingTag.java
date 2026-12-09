package com.gym.settings;

public enum SettingTag {

    SAFE("settings.tag.safe"),

    BUSINESS("settings.tag.business"),

    DANGEROUS("settings.tag.dangerous");

    private final String labelKey;

    SettingTag(String labelKey) {
        this.labelKey = labelKey;
    }

    public String labelKey() {
        return labelKey;
    }
}
