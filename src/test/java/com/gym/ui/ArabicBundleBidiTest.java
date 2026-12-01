package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

/**
 * Bundle-wide bidi hygiene rule for the Arabic strings.
 *
 * <p>The JavaFX text stack used by the app reorders RTL runs but does not mirror bracket
 * glyphs, it draws bidi control characters (RLM, LRI/RLI/PDI, ...) as tofu boxes, and
 * neutral separators such as the middot travel with the Latin digit run and land in the
 * wrong place. Arabic values therefore must not contain "(", ")", "·" or any bidi control
 * character; use an Arabic comma, a dash or plain wording instead (model:
 * {@code membership.tier.stats} uses "،" with the same placeholder order as English).
 * Verified through the screenshot harness.
 */
class ArabicBundleBidiTest {

    private static ResourceBundle arabic() throws Exception {
        try (var in = ArabicBundleBidiTest.class
                .getResourceAsStream("/com/gym/i18n/messages_ar.properties")) {
            return new PropertyResourceBundle(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    private static boolean banned(int cp) {
        return cp == '(' || cp == ')' || cp == 0x00B7
                || cp == 0x200E || cp == 0x200F
                || (cp >= 0x202A && cp <= 0x202E)
                || (cp >= 0x2066 && cp <= 0x2069);
    }

    @Test
    void noArabicValueContainsBracketsMiddotsOrBidiControls() throws Exception {
        ResourceBundle ar = arabic();
        List<String> bad = new ArrayList<>();
        for (String key : ar.keySet()) {
            if (ar.getString(key).codePoints().anyMatch(ArabicBundleBidiTest::banned)) {
                bad.add(key);
            }
        }
        assertTrue(bad.isEmpty(), "AR values with banned characters: " + bad);
    }

    @Test
    void tierStatsKeepsArabicCommaAndPlaceholderOrder() throws Exception {
        String v = arabic().getString("membership.tier.stats").trim();
        assertTrue(v.contains("،"), v);
        assertTrue(v.indexOf("{0}") < v.indexOf("{1}"), "same placeholder order as EN: " + v);
        assertFalse(v.contains("·"), v);
    }
}
