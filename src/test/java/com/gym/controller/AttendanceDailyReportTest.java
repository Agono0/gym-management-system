package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.ui.I18n;
import java.util.List;
import org.junit.jupiter.api.Test;

class AttendanceDailyReportTest {

    private static AttendanceController.AttendanceRow row(int id, int customerId, String member,
            boolean inside) {
        String status = I18n.tr(inside
                ? "attendance.status.checkedIn"
                : "attendance.status.checkedOut");
        return new AttendanceController.AttendanceRow(id, customerId, "09:00", member, "Gold",
                status);
    }

    @Test
    void checkInsCountEveryArrivalNotOnlyTheMembersStillInside() {
        List<AttendanceController.AttendanceRow> rows = List.of(
                row(3, 103, "Hana", true),
                row(2, 102, "Omar", false),
                row(1, 101, "Sara", false));

        AttendanceController.DailyReportCounts counts =
                AttendanceController.dailyReportCounts(rows);

        assertEquals(3, counts.checkIns());
        assertEquals(2, counts.checkOuts());
        assertEquals(3, counts.distinctMembers());
    }

    @Test
    void membersWhoShareANameCountOnceEach() {
        List<AttendanceController.AttendanceRow> rows = List.of(
                row(2, 102, "Ahmed Ali", true),
                row(1, 101, "Ahmed Ali", false));

        AttendanceController.DailyReportCounts counts =
                AttendanceController.dailyReportCounts(rows);

        assertEquals(2, counts.distinctMembers());
    }

    @Test
    void emptySnapshotReportsZeros() {
        assertEquals(new AttendanceController.DailyReportCounts(0, 0, 0),
                AttendanceController.dailyReportCounts(List.of()));
        assertEquals(new AttendanceController.DailyReportCounts(0, 0, 0),
                AttendanceController.dailyReportCounts(null));
    }
}
