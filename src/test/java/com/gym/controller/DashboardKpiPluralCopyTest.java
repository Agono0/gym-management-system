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
        assertEquals("من 4 أعضاء بالقائمة", DashboardController.activeMembersDeltaCopy(false, 4).trim());
        assertEquals("من 4 أعضاء بالقائمة", CustomerListController.rosterActiveDeltaCopy(4).trim());
    }

    @Test
    void arabicKeepsTheSingularAndTheElevenAndUpForm() {
        I18n.setLocale(Locale.forLanguageTag("ar"));
        assertEquals("من 1 دفعة", DashboardController.revenueDeltaCopy(true, 1).trim());
        assertEquals("من 1 عضو بالقائمة", DashboardController.activeMembersDeltaCopy(false, 1).trim());
        assertEquals("من 15 دفعة", DashboardController.revenueDeltaCopy(true, 15).trim());
        assertEquals("من 15 عضو بالقائمة", CustomerListController.rosterActiveDeltaCopy(15).trim());
    }

    @Test
    void theSlotCapTheCohortTheSaturationLineAndTheExportNoticeAgreeWithTheirCount() {
        assertEquals("1 Customer", I18n.countCopy("availability.slot.capAthletes.one",
                "availability.slot.capAthletes.few", "availability.slot.capAthletes", 1).trim());
        assertEquals("4 Customers", I18n.countCopy("availability.slot.capAthletes.one",
                "availability.slot.capAthletes.few", "availability.slot.capAthletes", 4).trim());
        assertEquals("15 Customers", I18n.countCopy("availability.slot.capAthletes.one",
                "availability.slot.capAthletes.few", "availability.slot.capAthletes", 15).trim());
        assertEquals("1 active assigned customer", I18n.countCopy("coach.cohort.count.one",
                "coach.cohort.count.few", "coach.cohort.count", 1).trim());
        assertEquals("4 active assigned customers", I18n.countCopy("coach.cohort.count.one",
                "coach.cohort.count.few", "coach.cohort.count", 4).trim());
        assertEquals("4 / 20 customers of the published cap",
                I18n.countCopy("trainers.stat.utilizationDetail.one",
                        "trainers.stat.utilizationDetail.few",
                        "trainers.stat.utilizationDetail", 4, 4, 20).trim());
        assertEquals("Copied 4 customers as CSV to the clipboard.",
                I18n.countCopy("roster.status.exported.one", "roster.status.exported.few",
                        "roster.status.exported", 4).trim());
    }

    @Test
    void theSameFourStringsAgreeInArabic() {
        I18n.setLocale(Locale.forLanguageTag("ar"));
        assertEquals("4 عملاء", I18n.countCopy("availability.slot.capAthletes.one",
                "availability.slot.capAthletes.few", "availability.slot.capAthletes", 4).trim());
        assertEquals("15 عميل", I18n.countCopy("availability.slot.capAthletes.one",
                "availability.slot.capAthletes.few", "availability.slot.capAthletes", 15).trim());
        assertEquals("1 عميل", I18n.countCopy("availability.slot.capAthletes.one",
                "availability.slot.capAthletes.few", "availability.slot.capAthletes", 1).trim());
        assertEquals("4 عملاء نشطين معيَّنين", I18n.countCopy("coach.cohort.count.one",
                "coach.cohort.count.few", "coach.cohort.count", 4).trim());
        assertEquals("4 / 20 عملاء من السعة المنشورة",
                I18n.countCopy("trainers.stat.utilizationDetail.one",
                        "trainers.stat.utilizationDetail.few",
                        "trainers.stat.utilizationDetail", 4, 4, 20).trim());
        assertEquals("اتنسخ 4 عملاء كـ CSV على الحافظة.",
                I18n.countCopy("roster.status.exported.one", "roster.status.exported.few",
                        "roster.status.exported", 4).trim());
    }
}
