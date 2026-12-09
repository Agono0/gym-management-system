package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.InvalidFieldException;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class SessionCancellationNoticeTest {

    private static final LocalDateTime NOON = LocalDateTime.of(2026, 12, 10, 12, 0);

    private static Session at(String date, String startTime) {
        return new Session(0, 1, 1, date, startTime, 60, SessionStatus.CONFIRMED, null, null, null, null, null);
    }

    @Test
    void threeHoursAheadIsFree() throws Exception {
        SessionDao dao = new SessionDao();
        Session session = at("2026-12-10", "15:00");

        assertEquals(180, dao.cancelNoticeMinutes(session, NOON));
        assertTrue(dao.isFreeCancellation(session, NOON));
    }

    @Test
    void exactlyTwoHoursAheadIsStillFree() throws Exception {
        SessionDao dao = new SessionDao();
        Session session = at("2026-12-10", "14:00");

        assertEquals(120, dao.cancelNoticeMinutes(session, NOON));
        assertTrue(dao.isFreeCancellation(session, NOON), "the rule reads two hours or more as free");
    }

    @Test
    void oneMinuteInsideTheWindowIsLateButStillAllowed() throws Exception {
        SessionDao dao = new SessionDao();
        Session session = at("2026-12-10", "13:59");

        assertEquals(119, dao.cancelNoticeMinutes(session, NOON));
        assertFalse(dao.isFreeCancellation(session, NOON));
    }

    @Test
    void aSessionThatAlreadyStartedReportsNegativeNotice() throws Exception {
        SessionDao dao = new SessionDao();
        Session session = at("2026-12-10", "11:00");

        assertEquals(-60, dao.cancelNoticeMinutes(session, NOON));
        assertFalse(dao.isFreeCancellation(session, NOON));
    }

    @Test
    void tomorrowMorningCrossesTheDayBoundaryCorrectly() throws Exception {
        SessionDao dao = new SessionDao();
        Session session = at("2026-12-11", "09:00");

        assertEquals(21 * 60, dao.cancelNoticeMinutes(session, NOON));
        assertTrue(dao.isFreeCancellation(session, NOON));
    }

    @Test
    void aMalformedStartIsRefusedRatherThanGuessed() {
        assertThrows(InvalidFieldException.class, () -> at("2026-12-10", "9am"));
        assertThrows(InvalidFieldException.class, () -> at("2026-02-31", "09:00"));
    }

    @Test
    void theNoticeIsMeasuredAgainstThePassedClockNotTheSystemClock() throws Exception {
        SessionDao dao = new SessionDao();
        Session session = at("2026-12-10", "12:30");

        assertTrue(dao.isFreeCancellation(session, NOON.minusMinutes(120)));
        assertFalse(dao.isFreeCancellation(session, NOON.plusMinutes(10)));
        assertEquals(30, dao.cancelNoticeMinutes(session, NOON));
        assertEquals(150, dao.cancelNoticeMinutes(session, NOON.minusMinutes(120)));
    }
}
