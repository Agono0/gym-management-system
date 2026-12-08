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

/**
 * Rule 10, in one place: a cancellation at least two hours before the start is free, and a later
 * one is still a cancellation with its reason recorded.
 *
 * The same arithmetic lives inline in {@code GymRulesHelper.cancelSession} and in
 * {@code ScheduleController.onCancel}, so the rule is computed in two entry points and tested in
 * neither. These cases pin the boundary so either caller can be checked against it, and they pin
 * the day boundary, which is where a copy of this sum goes wrong first.
 */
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
        // 09:00 tomorrow is 21 hours after noon today, so the day change must not reset the clock.
        Session session = at("2026-12-11", "09:00");

        assertEquals(21 * 60, dao.cancelNoticeMinutes(session, NOON));
        assertTrue(dao.isFreeCancellation(session, NOON));
    }

    @Test
    void aMalformedStartIsRefusedRatherThanGuessed() {
        // A start that is not HH:mm, and a date that is not a real day, are both refused when the
        // session is built, so no caller can measure a notice against a guessed instant.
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
