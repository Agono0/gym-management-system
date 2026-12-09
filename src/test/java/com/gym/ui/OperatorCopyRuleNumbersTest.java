package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class OperatorCopyRuleNumbersTest {

    private static final Pattern RULE_NUMBER = Pattern.compile("(?i)rule[\\s-]*\\d");

    private static final String ARABIC_RULE = "\u0627\u0644\u0642\u0627\u0639\u062f\u0629";

    @Test
    void noBundleValueNamesARule() {
        List<String> offenders = new ArrayList<>();
        for (Locale language : List.of(Locale.ENGLISH, Locale.forLanguageTag("ar"))) {
            ResourceBundle bundle = ResourceBundle.getBundle("com.gym.i18n.messages", language);
            for (String key : bundle.keySet()) {
                String value = bundle.getString(key);
                if (RULE_NUMBER.matcher(value).find() || value.contains(ARABIC_RULE)) {
                    offenders.add(language + " " + key + " = " + value);
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "operator copy must not name an internal rule number: " + offenders);
    }
}
