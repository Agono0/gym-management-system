package com.gym.settings;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

public final class SettingsRegistry {

    public static final String GYM_NAME = "gym.name";

    public static final String CURRENCY_CODE = "currency.code";

    public static final String RECEIPT_PREFIX = "receipt.prefix";

    public static final String DEFAULT_GYM_NAME = "GYM";

    public static final String DEFAULT_CURRENCY = "EGP";

    public static final String DEFAULT_RECEIPT_PREFIX = "REC";

    private static final List<SettingDefinition> DEFINITIONS = List.of(
            new SettingDefinition(GYM_NAME, SettingGroup.IDENTITY, SettingTag.SAFE,
                    DEFAULT_GYM_NAME, Pattern.compile("[^\\s].{0,59}"), 1, 60),
            new SettingDefinition(CURRENCY_CODE, SettingGroup.PAYMENTS, SettingTag.DANGEROUS,
                    DEFAULT_CURRENCY, Pattern.compile("[A-Z]{3}"), 3, 3,
                    "settings.error.currencyCode"),
            new SettingDefinition(RECEIPT_PREFIX, SettingGroup.PAYMENTS, SettingTag.BUSINESS,
                    DEFAULT_RECEIPT_PREFIX, Pattern.compile("[A-Z][A-Z0-9]{0,5}"), 1, 6));

    private SettingsRegistry() {
    }

    public static List<SettingDefinition> definitions() {
        return DEFINITIONS;
    }

    public static Optional<SettingDefinition> find(String key) {
        return DEFINITIONS.stream().filter(d -> d.key().equals(key)).findFirst();
    }

    public static SettingDefinition require(String key) {
        return find(key).orElseThrow(() -> new IllegalArgumentException("unknown setting: " + key));
    }
}
