package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.ui.I18n;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DashboardKpiPluralCopyTest {

    @BeforeEach
    void english() {
        I18n.setLocale(Locale.ENGLISH);
    }

    @AfterEach
    void restoreEnglish() {
        I18n.setLocale(Locale.ENGLISH);
    }

    @Test
    void onePaymentReadsAsOnePayment() {
        assertEquals("from 1 payment", DashboardController.revenueDeltaCopy(true, 1).trim());
        assertEquals("from 1 payment today", DashboardController.revenueDeltaCopy(false, 1).trim());
    }

    @Test
    void fourPaymentsStayPluralInEnglish() {
        assertEquals("from 4 payments", DashboardController.revenueDeltaCopy(true, 4).trim());
        assertEquals("from 4 payments today", DashboardController.revenueDeltaCopy(false, 4).trim());
    }

    @Test
    void everyOtherCountKeepsThePlural() {
        assertEquals("from 0 payments", DashboardController.revenueDeltaCopy(true, 0).trim());
        assertEquals("from 11 payments today", DashboardController.revenueDeltaCopy(false, 11).trim());
    }

    @Test
    void oneMemberOnTheRosterReadsAsOneMember() {
        assertEquals("of 1 member on roster", DashboardController.activeMembersDeltaCopy(false, 1).trim());
        assertEquals("of 24 members on roster", DashboardController.activeMembersDeltaCopy(false, 24).trim());
        assertEquals("of 1 total", DashboardController.activeMembersDeltaCopy(true, 1).trim());
        assertEquals("of 1 member on roster", CustomerListController.rosterActiveDeltaCopy(1).trim());
        assertEquals("of 6 members on roster", CustomerListController.rosterActiveDeltaCopy(6).trim());
    }

    @Test
    void arabicTakesTheThreeToTenFormForACountOfFour() {
        I18n.setLocale(Locale.forLanguageTag("ar"));
        assertEquals("من 4 دفعات", DashboardController.revenueDeltaCopy(true, 4).trim());
        assertEquals("من 4 دفعات النهاردة", DashboardController.revenueDeltaCopy(false, 4).trim());
        assertEquals("من 4 أعضاء في القائمة", DashboardController.activeMembersDeltaCopy(false, 4).trim());
        assertEquals("من 4 أعضاء في القائمة", CustomerListController.rosterActiveDeltaCopy(4).trim());
    }

    @Test
    void arabicKeepsTheSingularAndTheElevenAndUpForm() {
        I18n.setLocale(Locale.forLanguageTag("ar"));
        assertEquals("من 1 دفعة", DashboardController.revenueDeltaCopy(true, 1).trim());
        assertEquals("من 1 عضو في القائمة", DashboardController.activeMembersDeltaCopy(false, 1).trim());
        assertEquals("من 15 دفعة", DashboardController.revenueDeltaCopy(true, 15).trim());
        assertEquals("من 15 عضو في القائمة", CustomerListController.rosterActiveDeltaCopy(15).trim());
    }
}
