package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Bundle-wide bidi and Arabic-copy rule for the Arabic strings (DECISIONS 92).
 *
 * <p>The JavaFX text stack used by the app reorders RTL runs but does not mirror bracket
 * glyphs, it draws bidi control characters (RLM, LRI/RLI/PDI, ...) as tofu boxes, and
 * neutral separators such as the middot travel with the Latin digit run and land in the
 * wrong place, and a "+" next to Arabic wording detaches and reorders whole segments
 * (verified on the populated medical screen). Arabic values therefore must not contain "(",
 * ")", "[", "]", "\"", "|", a straight quote, "?" or any bidi control character, nor a
 * bullet or a slash glued to an Arabic letter, nor a "+" unless it sits inside a Latin token
 * ("Ctrl+K", "Ctrl + K"), nor an ASCII comparison or arrow next to Arabic wording; use an
 * Arabic comma, a dash or plain wording instead (model: {@code membership.tier.stats} uses
 * "،" with the same placeholder order as English).
 *
 * <p>Two further rules keep the translation itself honest: every English key has an Arabic
 * value with the same MessageFormat placeholders, and an Arabic value is not just the
 * English one copied across, except for the language-neutral keys listed in
 * {@link #NEUTRAL_KEYS}.
 *
 * <p>Every visually found Arabic defect becomes a banned class here, so the guard, not a
 * reader's attention, is what keeps the bundle correct.
 */
class ArabicBundleBidiTest {

    private static ResourceBundle arabic() throws Exception {
        return bundle("/com/gym/i18n/messages_ar.properties");
    }

    private static ResourceBundle english() throws Exception {
        return bundle("/com/gym/i18n/messages.properties");
    }

    private static ResourceBundle bundle(String resource) throws Exception {
        try (var in = ArabicBundleBidiTest.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("missing bundle " + resource);
            }
            return new PropertyResourceBundle(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    /** A single character that must never appear in an Arabic value. */
    private static boolean banned(int cp) {
        return cp == '(' || cp == ')' || cp == '[' || cp == ']'
                || cp == '"' || cp == '\'' || cp == '?'
                || cp == '\\' || cp == '|'
                || cp == 0x00B7 || cp == 0x2022
                || cp == 0x200E || cp == 0x200F
                || (cp >= 0x202A && cp <= 0x202E)
                || (cp >= 0x2066 && cp <= 0x2069);
    }

    /** Slash glued to an Arabic letter (no surrounding space): the run splitter reverses it. */
    private static final Pattern UNSPACED_ARABIC_SLASH =
            Pattern.compile("[\u0600-\u06FF\u0750-\u077F]/|/[\u0600-\u06FF\u0750-\u077F]");

    /** ASCII arrows and double colons: both are neutral glyphs with no Arabic reading. */
    private static final Pattern ASCII_SEPARATOR =
            Pattern.compile("::|->|=>");

    /** Whitespace where Arabic punctuation belongs immediately after the word. */
    private static final Pattern SPACE_BEFORE_PUNCTUATION =
            Pattern.compile("\\s[.،:!؟]");

    private static final Pattern ARABIC = Pattern.compile("[\u0600-\u06FF\u0750-\u077F]");

    private static boolean latinBefore(String v, int i) {
        int j = i - 1;
        while (j >= 0 && v.charAt(j) == ' ') {
            j--;
        }
        return j >= 0 && v.charAt(j) < 128 && Character.isLetterOrDigit(v.charAt(j));
    }

    private static boolean latinAfter(String v, int i) {
        int j = i + 1;
        while (j < v.length() && v.charAt(j) == ' ') {
            j++;
        }
        return j < v.length() && v.charAt(j) < 128 && Character.isLetterOrDigit(v.charAt(j));
    }

    private static List<String> keysWith(ResourceBundle bundle, Pattern pattern) {
        List<String> bad = new ArrayList<>();
        for (String key : bundle.keySet()) {
            if (pattern.matcher(bundle.getString(key)).find()) {
                bad.add(key);
            }
        }
        return bad;
    }

    @Test
    void noArabicValueContainsBracketsQuotesMiddotsBulletsOrBidiControls() throws Exception {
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
            if (v.charAt(i) == '+' && !(latinBefore(v, i) && latinAfter(v, i))) {
                return true;
            }
        }
        return false;
    }

    @Test
    void noArabicValueHasAnUnspacedSlashNextToArabic() throws Exception {
        List<String> bad = keysWith(arabic(), UNSPACED_ARABIC_SLASH);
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
    void noArabicValueHasAnAsciiArrowOrDoubleColon() throws Exception {
        List<String> bad = keysWith(arabic(), ASCII_SEPARATOR);
        assertTrue(bad.isEmpty(),
                "AR values with '::', '->' or '=>' (use an Arabic comma, a dash or wording): " + bad);
    }

    /**
     * A comparison sign is neutral too. It is legal inside a Latin code token
     * ("startTime &lt; endTime" is quoted from the rule text), and wrong the moment Arabic
     * wording sits on either side of it.
     */
    @Test
    void noArabicValueHasAnAsciiComparisonNextToArabicWording() throws Exception {
        ResourceBundle ar = arabic();
        List<String> bad = new ArrayList<>();
        for (String key : ar.keySet()) {
            String v = ar.getString(key);
            for (int i = 0; i < v.length(); i++) {
                char c = v.charAt(i);
                if ((c == '<' || c == '>' || c == '=') && !(latinBefore(v, i) && latinAfter(v, i))) {
                    bad.add(key);
                    break;
                }
            }
        }
        assertTrue(bad.isEmpty(),
                "AR values with '<', '>' or '=' next to Arabic wording (spell it out): " + bad);
    }

    @Test
    void noArabicValueHasASpaceWhereItsPunctuationBelongs() throws Exception {
        List<String> bad = keysWith(arabic(), SPACE_BEFORE_PUNCTUATION);
        assertTrue(bad.isEmpty(),
                "AR values with a space before '.', '،', ':', '!' or '؟': " + bad);
    }

    @Test
    void everyEnglishKeyHasAnArabicValueWithTheSamePlaceholders() throws Exception {
        ResourceBundle en = english();
        ResourceBundle ar = arabic();
        Pattern placeholder = Pattern.compile("\\{(\\d+)}");

        List<String> missing = new ArrayList<>();
        for (String key : en.keySet()) {
            if (!ar.containsKey(key)) {
                missing.add(key);
            }
        }
        assertTrue(missing.isEmpty(), "keys present in English and missing in Arabic: " + missing);

        List<String> extra = new ArrayList<>();
        for (String key : ar.keySet()) {
            if (!en.containsKey(key)) {
                extra.add(key);
            }
        }
        assertTrue(extra.isEmpty(), "keys present in Arabic and missing in English: " + extra);

        List<String> mismatched = new ArrayList<>();
        for (String key : en.keySet()) {
            Set<String> expected = new LinkedHashSet<>();
            Matcher e = placeholder.matcher(en.getString(key));
            while (e.find()) {
                expected.add(e.group(1));
            }
            Set<String> actual = new LinkedHashSet<>();
            Matcher a = placeholder.matcher(ar.getString(key));
            while (a.find()) {
                actual.add(a.group(1));
            }
            if (!expected.equals(actual)) {
                mismatched.add(key + " " + expected + " != " + actual);
            }
        }
        assertTrue(mismatched.isEmpty(),
                "AR values with different MessageFormat placeholders than English: " + mismatched);
    }

    /**
     * Keys whose value is the same in both languages on purpose: brand strings, field tokens
     * (dates, keyboard keys), demo credentials, the empty-value dash and pure format patterns.
     * A key belongs here only when there is nothing to translate, never because the Arabic
     * translation is missing.
     */
    private static final Set<String> NEUTRAL_KEYS = Set.of(
            "attendance.report.line",      // "{0}: {1}" format only
            "shell.help.keys.admin",       // demo credentials
            "shell.help.keys.confirm",     // "Enter / Esc"
            "shell.help.keys.oldstaff",    // demo credentials
            "shell.help.keys.palette",     // "Ctrl + K"
            "shell.help.keys.product",     // product name
            "shell.snackbar.language.ar",  // already Arabic in both bundles
            "shell.telemetry.db",          // "DB: WAL ONLINE"
            "shell.title.long",            // "GYM-OS // ENTERPRISE 2026"
            "shell.title.short",           // "GYM-OS"
            "floor.inspect.emptyStatus",   // "—"
            "floor.inspect.emptyMaintenance", // "—"
            "gate.field.usernamePrompt",   // "admin"
            "gate.splash.title",           // "GYM-OS"
            "login.telemetry.badge",       // "TLS 1.3 / WAL ACTIVE"
            "progress.field.entryDateHint", // "YYYY-MM-DD"
            "progress.value.percent",      // "{0} %"
            "ui.value.percent",            // "{0} %"
            "schedule.dialog.dateHint",    // "YYYY-MM-DD"
            "trainers.domain.hiit",        // "HIIT"
            "trainers.stat.slotsValue",    // "{0} / {1}"
            "chart.a11y.funnel.stage",    // "{0} {1}"
            "payment.tender.20",           // "$20" quick-tender amount
            "payment.tender.50",           // "$50" quick-tender amount
            "payment.tender.100");         // "$100" quick-tender amount

    @Test
    void arabicValuesAreTranslatedUnlessTheyAreNeutralTokens() throws Exception {
        ResourceBundle en = english();
        ResourceBundle ar = arabic();
        List<String> copied = new ArrayList<>();
        for (String key : en.keySet()) {
            if (NEUTRAL_KEYS.contains(key)) {
                continue;
            }
            if (en.getString(key).trim().equals(ar.getString(key).trim())) {
                copied.add(key);
            }
        }
        assertTrue(copied.isEmpty(),
                "AR values copied from English instead of translated (add to NEUTRAL_KEYS only"
                        + " when there is nothing to translate): " + copied);
    }

    @Test
    void tierStatsKeepsArabicCommaAndPlaceholderOrder() throws Exception {
        String v = arabic().getString("membership.tier.stats").trim();
        assertTrue(v.contains("،"), v);
        assertTrue(v.indexOf("{0}") < v.indexOf("{1}"), "same placeholder order as EN: " + v);
        assertFalse(v.contains("·"), v);
    }
}
