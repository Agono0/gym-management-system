package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

/**
 * Every sentence in the app's bundles is read through {@link java.text.MessageFormat}, where a
 * single quote opens a literal run: anything inside it, a {0} included, is printed as written and
 * the quote itself disappears.
 *
 * <p>That is how the dangerous-settings guard came to tell a trial operator "Type (0) to confirm"
 * while the box below it said "Type CODE": one apostrophe in "Yesterday's 850" opened a run that
 * swallowed the placeholder. It was a single line in a thousand, which is exactly why it needs a
 * test over the whole bundle rather than a test over the sentence that was found.
 *
 * <p>This walks both bundles and fails on any value that puts a placeholder inside an unescaped
 * quote run, whatever the sentence is about.
 */
class I18nMessageFormatQuotesTest {

    @Test
    void noBundleValueHidesAPlaceholderInsideAnUnescapedQuote() {
        List<String> broken = new ArrayList<>();
        for (Locale language : List.of(Locale.ENGLISH, Locale.forLanguageTag("ar"))) {
            ResourceBundle bundle = ResourceBundle.getBundle("com.gym.i18n.messages", language);
            for (String key : bundle.keySet()) {
                String pattern = bundle.getString(key);
                if (placeholderInsideQuote(pattern)) {
                    broken.add(language + " " + key + " = " + pattern);
                }
            }
        }
        assertTrue(broken.isEmpty(),
                "a single quote opens a MessageFormat literal run, so these placeholders would be "
                        + "printed instead of substituted (double the apostrophe): " + broken);
    }

    /**
     * True when a placeholder sits inside a quote run. A doubled quote is MessageFormat's own
     * escape for one quote and is skipped as a pair, not treated as an opener.
     */
    private static boolean placeholderInsideQuote(String pattern) {
        boolean inQuote = false;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '\'') {
                if (i + 1 < pattern.length() && pattern.charAt(i + 1) == '\'') {
                    i++;
                    continue;
                }
                inQuote = !inQuote;
                continue;
            }
            if (inQuote && c == '{' && i + 1 < pattern.length()
                    && Character.isDigit(pattern.charAt(i + 1))) {
                return true;
            }
        }
        return false;
    }
}
