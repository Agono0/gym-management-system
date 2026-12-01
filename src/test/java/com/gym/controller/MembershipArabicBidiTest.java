package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

/**
 * Guards the Arabic membership strings against bidi regressions.
 *
 * <p>The JavaFX text stack used by the app reorders RTL runs but does not mirror bracket
 * glyphs, and it renders bidi control characters (RLM, LRI/RLI/PDI) as tofu boxes. The
 * membership parentheticals are therefore stored with pre-swapped parens, and the tier
 * stats separator is an Arabic comma: a neutral middot travels with the Latin digit run
 * and lands in the wrong place. Both forms were verified in the screenshot harness.
 */
class MembershipArabicBidiTest {

    private static ResourceBundle arabic() throws Exception {
        try (var in = MembershipArabicBidiTest.class
                .getResourceAsStream("/com/gym/i18n/messages_ar.properties")) {
            return new PropertyResourceBundle(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @Test
    void parentheticalsArePreSwappedForTheNonMirroringRenderer() throws Exception {
        ResourceBundle ar = arabic();
        for (String key : new String[] {"membership.action.freeze", "membership.action.unfreeze"}) {
            String v = ar.getString(key).trim();
            assertTrue(v.matches(".*\\)[^()]+\\(\\s*"),
                    "pre-swapped parens in " + key + ": " + v);
            assertFalse(
                    v.codePoints().anyMatch(cp -> cp == 0x200F || cp == 0x2066 || cp == 0x2067 || cp == 0x2069),
                    "bidi control chars render as tofu in " + key);
        }
    }

    @Test
    void tierStatsUsesArabicCommaSeparator() throws Exception {
        String v = arabic().getString("membership.tier.stats").trim();
        assertTrue(v.contains("،"), "Arabic comma separator: " + v);
        assertFalse(v.contains("·"), "neutral middot lands in the wrong run: " + v);
        assertTrue(v.contains("{0}") && v.contains("{1}"), v);
    }
}
