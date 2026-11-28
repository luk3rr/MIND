/*
 * Filename: StudyDayTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.clock

import kotlin.test.Test
import kotlin.test.assertEquals

private const val HOUR = 3_600_000L

/** 2026-03-10T00:00:00.000Z. */
private const val MARCH_10 = 1_773_100_800_000L

class StudyDayTest {
    @Test
    fun theDayTurnsOverAtFourOClockLocalTime() {
        assertEquals("2026-03-09", StudyDay.of(MARCH_10 + 4 * HOUR - 1, UTC))
        assertEquals("2026-03-10", StudyDay.of(MARCH_10 + 4 * HOUR, UTC))
        assertEquals("2026-03-10", StudyDay.of(MARCH_10 + 23 * HOUR, UTC))
        assertEquals("2026-03-10", StudyDay.of(MARCH_10 + 27 * HOUR + 59 * 60_000, UTC))
        assertEquals("2026-03-11", StudyDay.of(MARCH_10 + 28 * HOUR, UTC))
    }

    @Test
    fun theLocalClockMovesTheTurnover() {
        val behind: TzOffset = { 180 }
        assertEquals("2026-03-09", StudyDay.of(MARCH_10 + 2 * HOUR + 30 * 60_000, behind))
        assertEquals("2026-03-09", StudyDay.of(MARCH_10 + 6 * HOUR + 30 * 60_000, behind))
        assertEquals("2026-03-10", StudyDay.of(MARCH_10 + 7 * HOUR + 30 * 60_000, behind))
        val ahead: TzOffset = { -480 }
        assertEquals("2026-03-10", StudyDay.of(MARCH_10 + 20 * HOUR - 1, ahead))
        assertEquals("2026-03-11", StudyDay.of(MARCH_10 + 20 * HOUR, ahead))
        assertEquals("2026-03-10", StudyDay.of(MARCH_10 - 4 * HOUR, ahead))
    }

    @Test
    fun anotherRolloverHourMovesItToo() {
        assertEquals("2026-03-09", StudyDay.of(MARCH_10 + HOUR, UTC, rolloverHour = 2))
        assertEquals("2026-03-10", StudyDay.of(MARCH_10 + 2 * HOUR, UTC, rolloverHour = 2))
        assertEquals("2026-03-10", StudyDay.of(MARCH_10, UTC, rolloverHour = 0))
    }

    @Test
    fun theEndOfTheStudyDayIsTheNextTurnover() {
        assertEquals(MARCH_10 + 4 * HOUR, StudyDay.end(MARCH_10 + HOUR, UTC))
        assertEquals(MARCH_10 + 28 * HOUR, StudyDay.end(MARCH_10 + 4 * HOUR, UTC))
        assertEquals(MARCH_10 + 28 * HOUR, StudyDay.end(MARCH_10 + 15 * HOUR, UTC))
        assertEquals(MARCH_10 + 31 * HOUR, StudyDay.end(MARCH_10 + 15 * HOUR, { 180 }))
        assertEquals(MARCH_10 + 20 * HOUR, StudyDay.end(MARCH_10 + 15 * HOUR, { -480 }))
    }

    @Test
    fun instantsBeforeTheEpochAreHandledToo() {
        val before = -HOUR
        assertEquals("1969-12-31", StudyDay.of(before, UTC))
        assertEquals(4 * HOUR, StudyDay.end(before, UTC))
        assertEquals(-20 * HOUR, StudyDay.end(-25 * HOUR, UTC))
    }
}
