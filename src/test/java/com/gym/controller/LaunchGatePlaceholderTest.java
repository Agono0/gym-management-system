package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.ui.I18n;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * The sign-in box must not look pre-filled when it is empty.
 *
 * <p>The gate's username field carried the placeholder "admin" in both languages. A placeholder
 * is drawn inside an empty field, so the screen showed a username nobody had typed, the operator
 * pressed Sign in, and the gate answered "Enter your username to continue." - correct, and
 * impossible to reconcile with what was on screen. Typing over the placeholder worked, which is
 * how it stayed unnoticed. The password field beside it already read "Your password"; the
 * username now matches it.
 */
class LaunchGatePlaceholderTest {

    /** The accounts the seeders create: a placeholder must never be one of these. */
    private static final List<String> SEEDED_USERNAMES = List.of("admin", "manager", "staff");

    @Test
    void theUsernamePlaceholderIsAHintAndNotACredential() {
        for (Locale locale : List.of(Locale.ENGLISH, Locale.forLanguageTag("ar"))) {
            I18n.setLocale(locale);
            String prompt = I18n.tr("gate.field.usernamePrompt").trim();
            assertFalse(prompt.isEmpty(), "the username box needs a hint in " + locale);
            assertFalse(SEEDED_USERNAMES.contains(prompt.toLowerCase(Locale.ROOT)),
                    "the placeholder reads as a username that was typed: \"" + prompt + "\" ("
                            + locale + ")");
            assertTrue(prompt.length() > 6,
                    "a placeholder must read as a hint, not as a value: \"" + prompt + "\"");
        }
        I18n.setLocale(Locale.ENGLISH);
    }
}
