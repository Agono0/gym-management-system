package com.gym.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.Attendance;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AttendanceLedgerTest {

    @Test
    void aVisitLeftOpenFromAnEarlierDayStillCountsAsInside() {
        LocalDate today = LocalDate.now();
        List<Attendance> rows = List.of(
                new Attendance(1, 101, today.minusDays(1).toString(), "23:50", null),
                new Attendance(2, 102, today.toString(), "07:00", "08:00"));

        assertEquals(1, AttendanceLedger.insideNow(rows));
    }

    @Test
    void aClosedVisitAndAnEmptyLedgerAreNotInside() {
        assertEquals(0, AttendanceLedger.insideNow(List.of(
                new Attendance(1, 101, LocalDate.now().toString(), "07:00", "08:00"))));
        assertEquals(0, AttendanceLedger.insideNow(List.of()));
        assertEquals(0, AttendanceLedger.insideNow(null));
    }
}
