package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.ui.I18n;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The Schedule week range and day headers follow the UI locale instead of the JVM default. */
class ScheduleLocaleTest {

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
    void weekRangeUsesArabicMonthNamesInArabicLocale() throws Exception {
        Locale before = I18n.locale();
        try {
            I18n.setLocale(Locale.forLanguageTag("ar"));
            CompletableFuture<String> text = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    text.complete(new ScheduleController().getLblCurrentDateRange().getText());
                } catch (Throwable t) {
                    text.completeExceptionally(t);
                }
            });
            String range = text.get(30, TimeUnit.SECONDS);
            assertFalse(range.matches(".*[A-Za-z]{3}.*"), "no Latin month names in Arabic: " + range);
            assertTrue(range.chars().anyMatch(c -> c >= 0x0600 && c <= 0x06FF), range);
        } finally {
            I18n.setLocale(before);
        }
    }
}
