package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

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
