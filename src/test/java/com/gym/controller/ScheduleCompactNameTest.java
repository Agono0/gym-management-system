package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The agenda chip's compact name. Latin names abbreviate to an initial; Arabic names keep their
 * first word instead, because a lone Arabic letter is not a readable abbreviation and an alef
 * initial ("حسام الدين علي") drew as a bare vertical stroke that read as a stray bar in the grid.
 */
class ScheduleCompactNameTest {

    @Test
    void latinNamesAbbreviateToAnInitial() {
        assertEquals("Youssef A.", ScheduleController.compactName("Youssef Ahmed Salah"));
        assertEquals("Ahmed M.", ScheduleController.compactName("Ahmed Mostafa"));
    }

    @Test
    void arabicNamesKeepTheirFirstWord() {
        assertEquals("حسام", ScheduleController.compactName("حسام الدين علي"));
        assertEquals("هبة", ScheduleController.compactName("هبة ابراهيم"));
        assertEquals("محمد", ScheduleController.compactName("محمد احمد"));
    }

    @Test
    void singleTokensAndPlaceholdersPassThrough() {
        assertEquals("Nada", ScheduleController.compactName("Nada"));
        assertEquals("Member #5", ScheduleController.compactName("Member #5"));
        assertEquals("", ScheduleController.compactName(null));
    }
}
