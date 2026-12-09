package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.Attendance;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AttendanceChartDataTest {

    private static Attendance visit(String date, String checkIn) {
        return new Attendance(0, 1, date, checkIn, null);
    }

    @Test
    void weekDensityCountsCheckInsPerWeekdayAndHour() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        List<Attendance> records = List.of(
                visit("2026-12-08", "10:15"),
                visit("2026-12-08", "10:45"),
                visit("2026-12-09", "07:30"),
                visit("2026-12-02", "09:00"),
                visit("2026-12-08", "05:30"),
                visit("2026-12-08", "22:10"));

        double[][] density = AttendanceController.weekHourlyDensity(records, today);

        assertEquals(7, density.length);
        assertEquals(16, density[0].length);
        assertEquals(1.0, density[1][4]);
        assertEquals(0.5, density[2][1]);
        assertEquals(0.0, density[3][3]);
    }

    @Test
    void weekDensityIsEmptyWithoutCheckIns() {
        double[][] none = AttendanceController.weekHourlyDensity(List.of(),
                LocalDate.of(2026, 12, 9));
        assertEquals(0.0, none[1][4]);

        double[][] nullRecords = AttendanceController.weekHourlyDensity(null,
                LocalDate.of(2026, 12, 9));
        assertEquals(0.0, nullRecords[0][0]);
    }

    @Test
    void occupancyGaugeIsMeasuredInPeopleAgainstTheSafetyCap() {
        assertEquals(200, AttendanceController.SAFETY_CAP);
        assertEquals("/200", AttendanceController.occupancyGaugeUnit());
    }
}
