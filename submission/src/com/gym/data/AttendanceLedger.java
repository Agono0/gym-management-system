package com.gym.data;

import com.gym.model.Attendance;

import java.util.List;

public final class AttendanceLedger {

    private AttendanceLedger() {
    }

    public static boolean isOpen(Attendance row) {
        return row != null && (row.getCheckOut() == null || row.getCheckOut().isBlank());
    }

    public static int insideNow(List<Attendance> rows) {
        if (rows == null) {
            return 0;
        }
        int inside = 0;
        for (Attendance row : rows) {
            if (isOpen(row)) {
                inside++;
            }
        }
        return inside;
    }
}
