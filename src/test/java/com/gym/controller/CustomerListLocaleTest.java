package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.ui.I18n;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The roster's export header and its id/date display follow the UI locale instead of the JVM
 * default: the header is translated, the member number keeps Latin digits on an ar-EG machine,
 * and the join date is a locale date rather than the stored {@code yyyy-MM-dd} string.
 *
 * <p>These are the pure formatting seams of {@link CustomerListController}; the screen itself is
 * loaded by {@link FxmlScreensTest} and opened the way Scene Builder opens it by
 * {@link SceneBuilderContractTest}.
 */
class CustomerListLocaleTest {

    @BeforeAll
    static void startToolkit() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
    }

    @Test
    void memberNumberKeepsLatinDigitsUnderAnArabicDefaultLocale() {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"));
            assertEquals("0007", CustomerListController.memberNumber(7));
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void csvHeaderFollowsTheUiLanguage() {
        Locale before = I18n.locale();
        try {
            I18n.setLocale(Locale.ENGLISH);
            String english = CustomerListController.csvHeader();
            assertTrue(english.startsWith("\"ID\","), english);
            assertTrue(english.contains("\"Customer Full Name\""), english);
            assertTrue(english.endsWith("\n"), english);

            I18n.setLocale(Locale.forLanguageTag("ar"));
            String arabic = CustomerListController.csvHeader();
            assertFalse(arabic.contains("Athlete"), "the Arabic export must not keep English headers: " + arabic);
            assertTrue(arabic.chars().anyMatch(c -> c >= 0x0600 && c <= 0x06FF), arabic);
        } finally {
            I18n.setLocale(before);
        }
    }

    @Test
    void joinDateIsALocaleDateNotTheStoredIsoString() {
        Locale before = I18n.locale();
        try {
            I18n.setLocale(Locale.ENGLISH);
            assertEquals("Dec 01, 2026", CustomerListController.joinedForDisplay("2026-12-01"));

            I18n.setLocale(Locale.forLanguageTag("ar"));
            String arabic = CustomerListController.joinedForDisplay("2026-12-01");
            assertFalse(arabic.matches(".*[A-Za-z].*"), "no Latin month name in Arabic: " + arabic);
            assertTrue(arabic.chars().anyMatch(c -> c >= 0x0600 && c <= 0x06FF), arabic);

            assertEquals("", CustomerListController.joinedForDisplay(""));
            assertEquals("not a date", CustomerListController.joinedForDisplay("not a date"));
        } finally {
            I18n.setLocale(before);
        }
    }
}
