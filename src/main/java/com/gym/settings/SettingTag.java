package com.gym.settings;

/**
 * How much a setting can change the gym's world, which decides how hard the screen makes an admin
 * think before saving it.
 *
 * <ul>
 *   <li>{@link #SAFE} - wording and identity. Wrong reads badly, nothing else moves.</li>
 *   <li>{@link #BUSINESS} - a value a rule or a document depends on. Wrong needs a correction,
 *       not an apology.</li>
 *   <li>{@link #DANGEROUS} - a value that makes existing records mean something else without
 *       touching them. Saving one needs the admin to type a word, not to press a button.</li>
 * </ul>
 */
public enum SettingTag {

    /** Wording and identity: a wrong value reads badly and changes nothing else. */
    SAFE("settings.tag.safe"),

    /** A business value: something depends on it, so a wrong one has to be corrected. */
    BUSINESS("settings.tag.business"),

    /** A value that silently reinterprets existing records. Typed confirmation required. */
    DANGEROUS("settings.tag.dangerous");

    private final String labelKey;

    SettingTag(String labelKey) {
        this.labelKey = labelKey;
    }

    /** The bundle key of this tag's label, resolved in the language in force. */
    public String labelKey() {
        return labelKey;
    }
}
