package com.gym.settings;

public enum SettingGroup {

    IDENTITY("settings.group.identity"),

    PAYMENTS("settings.group.payments");

    private final String titleKey;

    SettingGroup(String titleKey) {
        this.titleKey = titleKey;
    }

    public String titleKey() {
        return titleKey;
    }
}
