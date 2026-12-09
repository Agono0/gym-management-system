package com.gym.settings;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Every setting the app stores, in the order the screen shows them.
 *
 * <p>A key belongs here only once something reads it: a value nobody consumes is a placeholder
 * with a nicer face. The hours and the schedule values the app still hard-codes are deliberately
 * absent until the screens that use them can take the change without moving a layout.
 */
public final class SettingsRegistry {

    /** The gym's own name, as it appears on the register header and the receipt. */
    public static final String GYM_NAME = "gym.name";

    /** The marker in front of every amount, and the one setting that can make records lie. */
    public static final String CURRENCY_CODE = "currency.code";

    /** The prefix of every receipt number the register issues. */
    public static final String RECEIPT_PREFIX = "receipt.prefix";

    /** The value of {@link #GYM_NAME} before an admin sets one. */
    public static final String DEFAULT_GYM_NAME = "GYM";

    /** The value of {@link #CURRENCY_CODE} before an admin sets one; today's constant. */
    public static final String DEFAULT_CURRENCY = "EGP";

    /** The value of {@link #RECEIPT_PREFIX} before an admin sets one. */
    public static final String DEFAULT_RECEIPT_PREFIX = "REC";

    /** Read in the order the screen lists them, group by group. */
    private static final List<SettingDefinition> DEFINITIONS = List.of(
            new SettingDefinition(GYM_NAME, SettingGroup.IDENTITY, SettingTag.SAFE,
                    DEFAULT_GYM_NAME, Pattern.compile("[^\\s].{0,59}"), 1, 60),
            new SettingDefinition(CURRENCY_CODE, SettingGroup.PAYMENTS, SettingTag.DANGEROUS,
                    DEFAULT_CURRENCY, Pattern.compile("[A-Z]{3}"), 3, 3,
                    // The row's helper says "Three capital letters", so a refusal that only said
                    // "does not match the format" told the operator nothing. This field's refusal
                    // names its own rule.
                    "settings.error.currencyCode"),
            new SettingDefinition(RECEIPT_PREFIX, SettingGroup.PAYMENTS, SettingTag.BUSINESS,
                    DEFAULT_RECEIPT_PREFIX, Pattern.compile("[A-Z][A-Z0-9]{0,5}"), 1, 6));

    private SettingsRegistry() {
    }

    /** Every setting, in screen order. */
    public static List<SettingDefinition> definitions() {
        return DEFINITIONS;
    }

    /**
     * Looks a setting up by key.
     *
     * @param key the stored key
     * @return the definition, or empty when no such setting exists
     */
    public static Optional<SettingDefinition> find(String key) {
        return DEFINITIONS.stream().filter(d -> d.key().equals(key)).findFirst();
    }

    /**
     * The definition for a key, or a refusal: writing an unknown key would store a value nothing
     * can ever read.
     *
     * @param key the stored key
     * @return the definition
     * @throws IllegalArgumentException when the key is not a setting
     */
    public static SettingDefinition require(String key) {
        return find(key).orElseThrow(() -> new IllegalArgumentException("unknown setting: " + key));
    }
}
