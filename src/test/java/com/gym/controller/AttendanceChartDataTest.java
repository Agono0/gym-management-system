package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.Attendance;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The attendance screen's charts: the peak-hours heatmap gets the week's real check-in density
 * (it used to be handed nothing at all), and the occupancy gauge's unit is the safety cap it
 * plots against rather than a percentage.
 */
class AttendanceChartDataTest {

    private static Attendance visit(String date, String checkIn) {
        return new Attendance(0, 1, date, checkIn, null);
    }

    @Test
    void weekDensityCountsCheckInsPerWeekdayAndHour() {
        // 2026-12-09 is a Wednesday, so the grid's Monday is 2026-12-07.
        LocalDate today = LocalDate.of(2026, 12, 9);
        List<Attendance> records = List.of(
                visit("2026-12-08", "10:15"),   // Tuesday 10:00
                visit("2026-12-08", "10:45"),   // Tuesday 10:00 again: the busiest cell
                visit("2026-12-09", "07:30"),   // Wednesday 07:00
                visit("2026-12-02", "09:00"),   // previous week: outside the grid
                visit("2026-12-08", "05:30"),   // before the 06:00 opening hour
                visit("2026-12-08", "22:10"));  // after the 21:00 closing hour

        double[][] density = AttendanceController.weekHourlyDensity(records, today);

        assertEquals(7, density.length);
        assertEquals(16, density[0].length);
        assertEquals(1.0, density[1][4]);   // Tuesday 10:00 holds both check-ins
        assertEquals(0.5, density[2][1]);   // Wednesday 07:00 is half the peak
        assertEquals(0.0, density[3][3]);   // nothing on Thursday 09:00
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
