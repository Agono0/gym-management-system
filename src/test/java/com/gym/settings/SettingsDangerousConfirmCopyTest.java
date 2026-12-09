package com.gym.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.ValidationException;
import com.gym.model.StaffRole;
import com.gym.ui.I18n;
import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SettingsDangerousConfirmCopyTest {

    private Path databaseFile;

    @BeforeEach
    void freshDatabase() throws Exception {
        databaseFile = Files.createTempFile("settings-copy-", ".db");
        DatabaseConnection.setDbUrl("jdbc:sqlite:" + databaseFile);
        DatabaseConnection.initializeDatabase();
        SettingsService.get().reload();
    }

    @AfterEach
    void dropDatabase() throws Exception {
        I18n.setLocale(Locale.ENGLISH);
        DatabaseConnection.resetDbUrl();
        SettingsService.get().reload();
        Files.deleteIfExists(databaseFile);
    }

    @Test
    void theEnglishConfirmSentenceShowsTheWordToType() {
        assertWordReachesTheSentence(Locale.ENGLISH);
    }

    @Test
    void theArabicConfirmSentenceShowsTheWordToType() {
        assertWordReachesTheSentence(Locale.forLanguageTag("ar"));
    }

    private static void assertWordReachesTheSentence(Locale language) {
        I18n.setLocale(language);
        String body = I18n.tr("settings.confirm.dangerous.body", "CODE");
        assertTrue(body.contains("CODE"),
                language + ": the sentence has to name the word to type, not a placeholder: " + body);
        assertFalse(body.contains("{"),
                language + ": a brace in the sentence is a placeholder that never substituted: " + body);
        assertFalse(body.contains("(0)"),
                language + ": the placeholder's own index reached the screen: " + body);
    }

    @Test
    void theEnglishSentenceStillReadsAsOneApostrophe() {
        String body = I18n.tr("settings.confirm.dangerous.body", "CODE");
        assertTrue(body.contains("Yesterday's 850"),
                "the apostrophe is escaped for MessageFormat, not doubled on screen: " + body);
    }

    @Test
    void aRefusedCurrencyCodeIsRefusedWithTheRuleItBroke() {
        ValidationException refused = assertThrows(ValidationException.class,
                () -> SettingsService.get().set(SettingsRegistry.CURRENCY_CODE, "egp",
                        StaffRole.ADMIN));

        String shown = I18n.tr(refused.getMessage());
        assertTrue(shown.contains("three capital letters"),
                "the refusal has to name the rule the row describes: " + shown);
        assertTrue(shown.contains("no digits"),
                "and the part of the rule the shape is easy to break: " + shown);
        assertFalse(shown.equals(I18n.tr("settings.error.format")),
                "the generic sentence tells the operator nothing: " + shown);

        assertEquals(SettingsRegistry.DEFAULT_CURRENCY, SettingsService.get().currencyCode(),
                "a refused code is not written");

        ValidationException digits = assertThrows(ValidationException.class,
                () -> SettingsService.get().set(SettingsRegistry.CURRENCY_CODE, "E1P",
                        StaffRole.ADMIN));
        assertTrue(I18n.tr(digits.getMessage()).contains("three capital letters"),
                "a digit in the code gets the same sentence: " + I18n.tr(digits.getMessage()));
    }
}
