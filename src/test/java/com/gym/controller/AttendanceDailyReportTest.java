package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.Attendance;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AttendanceDailyReportTest {

    private static Attendance visit(int id, int customerId, String date, String in, String out) {
        return new Attendance(id, customerId, date, in, out);
    }

    @Test
    void theReportCountsTheDayItIsGivenNotToday() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        List<Attendance> rows = List.of(
                visit(3, 103, "2026-12-09", "07:00", "08:00"),
                visit(2, 102, "2026-12-08", "10:00", null),
                visit(1, 101, "2026-12-08", "08:00", "09:00"));

        AttendanceController.DailyReportCounts yesterday =
                AttendanceController.dailyReportCounts(rows, today.minusDays(1), today);

        assertEquals(2, yesterday.checkIns());
        assertEquals(1, yesterday.checkOuts());
        assertEquals(2, yesterday.distinctMembers());
        assertEquals(1, yesterday.inside());
    }

    @Test
    void todayCountsOnlyTodaysRows() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        List<Attendance> rows = List.of(
                visit(3, 103, "2026-12-09", "07:00", "08:00"),
                visit(2, 102, "2026-12-08", "10:00", null));

        AttendanceController.DailyReportCounts counts =
                AttendanceController.dailyReportCounts(rows, today, today);

        assertEquals(1, counts.checkIns());
        assertEquals(1, counts.checkOuts());
        assertEquals(1, counts.distinctMembers());
        assertEquals(1, counts.inside());
    }

    @Test
    void emptySnapshotReportsZeros() {
        assertEquals(new AttendanceController.DailyReportCounts(0, 0, 0, 0),
                AttendanceController.dailyReportCounts(List.of(), LocalDate.of(2026, 12, 9), LocalDate.of(2026, 12, 9)));
        assertEquals(new AttendanceController.DailyReportCounts(0, 0, 0, 0),
                AttendanceController.dailyReportCounts(null, null, null));
    }

    @Test
    void aVisitClosedAfterMidnightCountsAsADepartureTheNextDay() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        List<Attendance> rows = List.of(
                visit(1, 101, "2026-12-08", "23:50", "07:10"),
                visit(2, 102, "2026-12-09", "09:00", null));

        AttendanceController.DailyReportCounts counts =
                AttendanceController.dailyReportCounts(rows, today, today);

        assertEquals(1, counts.checkIns());
        assertEquals(1, counts.checkOuts());
        assertEquals(1, counts.inside());
    }

    @Test
    void theSameVisitIsADepartureOfItsOwnDayWhenItClosesBeforeMidnight() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        List<Attendance> rows = List.of(
                visit(1, 101, "2026-12-08", "18:00", "19:30"));

        AttendanceController.DailyReportCounts yesterday =
                AttendanceController.dailyReportCounts(rows, today.minusDays(1), today);

        assertEquals(1, yesterday.checkOuts());
        assertEquals(0, yesterday.inside());
    }
}
