package com.gym.settings;

/**
 * The group a setting belongs to on the settings screen. Groups are how a cashier's admin finds a
 * value: identity, the way money is written, and the security rules that stay read-only.
 */
public enum SettingGroup {

    /** The gym's own name, as it appears on its documents. */
    IDENTITY("settings.group.identity"),

    /** How money and receipts are written. */
    PAYMENTS("settings.group.payments");

    private final String titleKey;

    SettingGroup(String titleKey) {
        this.titleKey = titleKey;
    }

    /** The bundle key of this group's title, resolved in the language in force. */
    public String titleKey() {
        return titleKey;
    }
}
