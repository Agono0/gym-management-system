package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.ui.I18n;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TrainerCoverageRadarTest {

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
    void countsCoachesPerDomain() {
        Map<String, Integer> counts = TrainerListController.domainCounts(List.of(
                "Strength & Conditioning",
                "Strength Conditioning",
                "Rehab & Pre/Postnatal"));

        assertEquals(2, counts.get("Strength"));
        assertEquals(2, counts.get("Conditioning"));
        assertEquals(1, counts.get("Rehab"));
        assertEquals(1, counts.get("Pre/Postnatal"));
        assertEquals(4, counts.size());
    }

    @Test
    void countsAreRawCoachCountsNotPercentages() {
        Map<String, Integer> counts = TrainerListController.domainCounts(List.of(
                "Yoga", "Yoga", "Yoga", "HIIT"));
        assertEquals(3, counts.get("Yoga"));
        assertEquals(1, counts.get("HIIT"));
        assertFalse(counts.containsValue(100), "a count of 3 coaches must not read as 100");
        assertTrue(counts.get("Yoga") > counts.get("HIIT"));
    }

    @Test
    void domainNamesKeepTheAppsOwnSpelling() {
        assertEquals("Pre/Postnatal", TrainerListController.domainName("pre/postnatal"));
        assertEquals("HIIT", TrainerListController.domainName("hiit"));
        assertEquals("CrossFit", TrainerListController.domainName("crossfit"));
        assertEquals("Pre/Postnatal", TrainerListController.domainName("Pre/Postnatal"));
        assertEquals("Hypertrophy", TrainerListController.domainName("hypertrophy"));
        assertEquals("Boxing", TrainerListController.domainName("Boxing"));
        assertNull(TrainerListController.domainName("  "));
    }

    @Test
    void storedCaseVariantsCountAsOneDomain() {
        Map<String, Integer> counts = TrainerListController.domainCounts(List.of(
                "strength", "Strength", "STRENGTH"));
        assertEquals(3, counts.get("Strength"));
        assertEquals(1, counts.size());
    }

    @Test
    void domainNamesStayEnglishWhenTheSessionIsArabic() {
        Locale before = I18n.locale();
        try {
            I18n.setLocale(Locale.forLanguageTag("ar"));
            assertEquals("Strength", TrainerListController.domainName("strength"));
            assertEquals("Pre/Postnatal", TrainerListController.domainName("pre/postnatal"));
            assertEquals(1, TrainerListController.domainCounts(List.of("Strength")).get("Strength"));
        } finally {
            I18n.setLocale(before);
        }
    }

    @Test
    void ignoresBlankAndSingleLetterWords() {
        assertTrue(TrainerListController.domainCounts(List.of("Hi", "&", "")).isEmpty());
        assertTrue(TrainerListController.domainCounts(List.of()).isEmpty());
        assertTrue(TrainerListController.domainCounts(null).isEmpty());
    }
}
