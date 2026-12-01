package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Bundle-wide bidi hygiene rule for the Arabic strings.
 *
 * <p>The JavaFX text stack used by the app reorders RTL runs but does not mirror bracket
 * glyphs, it draws bidi control characters (RLM, LRI/RLI/PDI, ...) as tofu boxes, and
 * neutral separators such as the middot travel with the Latin digit run and land in the
 * wrong place, and a "+" next to Arabic wording detaches and reorders whole segments
 * (verified on the populated medical screen). Arabic values therefore must not contain "(",
 * ")", "·" or any bidi control character, nor a bullet or a slash glued to an Arabic
 * letter, nor a "+" unless it sits inside a Latin token ("Ctrl+K", "Ctrl + K"); use an
 * Arabic comma, a
 * dash or plain wording instead (model:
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
        return cp == '(' || cp == ')' || cp == 0x00B7 || cp == 0x2022
                || cp == 0x200E || cp == 0x200F
                || (cp >= 0x202A && cp <= 0x202E)
                || (cp >= 0x2066 && cp <= 0x2069);
    }

    /** Slash glued to an Arabic letter (no surrounding space): the run splitter reverses it. */
    private static final Pattern UNSPACED_ARABIC_SLASH =
            Pattern.compile("[\u0600-\u06FF\u0750-\u077F]/|/[\u0600-\u06FF\u0750-\u077F]");

    @Test
    void noArabicValueContainsBracketsMiddotsBulletsOrBidiControls() throws Exception {
        ResourceBundle ar = arabic();
        List<String> bad = new ArrayList<>();
        for (String key : ar.keySet()) {
            if (ar.getString(key).codePoints().anyMatch(ArabicBundleBidiTest::banned)) {
                bad.add(key);
            }
        }
        assertTrue(bad.isEmpty(), "AR values with banned characters: " + bad);
    }

    /**
     * A "+" is neutral: next to Arabic wording it detaches and reorders whole segments.
     * It survives only inside a Latin token (Latin/digit as the nearest non-space on both sides).
     */
    private static boolean hasUnsafePlus(String v) {
        for (int i = 0; i < v.length(); i++) {
            if (v.charAt(i) != '+') {
                continue;
            }
            int before = i - 1;
            while (before >= 0 && v.charAt(before) == ' ') {
                before--;
            }
            int after = i + 1;
            while (after < v.length() && v.charAt(after) == ' ') {
                after++;
            }
            boolean latinBefore = before >= 0
                    && v.charAt(before) < 128 && Character.isLetterOrDigit(v.charAt(before));
            boolean latinAfter = after < v.length()
                    && v.charAt(after) < 128 && Character.isLetterOrDigit(v.charAt(after));
            if (!(latinBefore && latinAfter)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void noArabicValueHasAnUnspacedSlashNextToArabic() throws Exception {
        ResourceBundle ar = arabic();
        List<String> bad = new ArrayList<>();
        for (String key : ar.keySet()) {
            if (UNSPACED_ARABIC_SLASH.matcher(ar.getString(key)).find()) {
                bad.add(key);
            }
        }
        assertTrue(bad.isEmpty(),
                "AR values with an unspaced slash (spaced ' / ' is fine): " + bad);
    }

    @Test
    void noArabicValueHasAPlusOutsideALatinToken() throws Exception {
        ResourceBundle ar = arabic();
        List<String> bad = new ArrayList<>();
        for (String key : ar.keySet()) {
            if (hasUnsafePlus(ar.getString(key))) {
                bad.add(key);
            }
        }
        assertTrue(bad.isEmpty(),
                "AR values with a '+' outside a Latin token (spell the wording out): " + bad);
    }

    @Test
    void tierStatsKeepsArabicCommaAndPlaceholderOrder() throws Exception {
        String v = arabic().getString("membership.tier.stats").trim();
        assertTrue(v.contains("،"), v);
        assertTrue(v.indexOf("{0}") < v.indexOf("{1}"), "same placeholder order as EN: " + v);
        assertFalse(v.contains("·"), v);
    }
}
