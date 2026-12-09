package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The coaching-domain radar plots the number of coaches per specialization. It used to plot each
 * count scaled to the biggest one, so its tooltip read "Coaches per domain / Strength: 100.0" for
 * a roster of four.
 */
class TrainerCoverageRadarTest {

    @Test
    void countsCoachesPerDomain() {
        Map<String, Integer> counts = TrainerListController.domainCounts(List.of(
                "Strength & Conditioning",
                "Strength Conditioning",
                "Rehab & Pre/Postnatal"));

        assertEquals(2, counts.get("Strength"));
        assertEquals(2, counts.get("Conditioning"));
        assertEquals(1, counts.get("Rehab"));
        // "Pre/Postnatal" is one domain, not two: the slash pair is not a separator.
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
        // A word in the gym vocabulary takes the vocabulary's spelling, not a re-capitalized
        // lowercase copy: the radar axis used to read "Pre/postnatal" and "Hiit".
        assertEquals("Pre/Postnatal", TrainerListController.domainName("pre/postnatal"));
        assertEquals("HIIT", TrainerListController.domainName("hiit"));
        assertEquals("CrossFit", TrainerListController.domainName("crossfit"));
        // Free text keeps the capitals its author typed, and only gains a leading one.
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
    void ignoresBlankAndSingleLetterWords() {
        assertTrue(TrainerListController.domainCounts(List.of("Hi", "&", "")).isEmpty());
        assertTrue(TrainerListController.domainCounts(List.of()).isEmpty());
        assertTrue(TrainerListController.domainCounts(null).isEmpty());
    }
}
