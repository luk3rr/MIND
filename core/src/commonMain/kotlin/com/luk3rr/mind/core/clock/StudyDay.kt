/*
 * Filename: StudyDay.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.clock

import com.luk3rr.mind.core.fsrs.Iso

/** The time now, in epoch milliseconds (UTC). Nothing in the domain reads the system clock by itself. */
typealias Clock = () -> Long

/** How many minutes the local clock is behind UTC at an instant, like `Date.getTimezoneOffset`. */
typealias TzOffset = (Long) -> Int

/** A time zone that is always UTC, for tests and for places where the zone does not matter. */
val UTC: TzOffset = { 0 }

private const val HOUR_MS = 3_600_000L
private const val MINUTE_MS = 60_000L
private const val DAY_MS = 86_400_000L
private const val DATE_LENGTH = 10

/** The hour of the local day at which the study day turns over: until 4 a.m. it is still the day before. */
const val DAY_ROLLOVER_HOUR: Int = 4

/** The instant, in epoch milliseconds, of an ISO date and time in UTC. */
fun instantOf(isoUtc: String): Long = Iso.parse(isoUtc)

/** The study day an instant belongs to and when it ends, with the rules of the TypeScript core. */
object StudyDay {
    /** The study day (an ISO date) of an instant; the day turns over at [rolloverHour] local time. */
    fun of(instantMs: Long, tz: TzOffset, rolloverHour: Int = DAY_ROLLOVER_HOUR): String {
        val local = instantMs - tz(instantMs) * MINUTE_MS - rolloverHour * HOUR_MS
        return Iso.format(local).substring(0, DATE_LENGTH)
    }

    /** The next turnover of the study day after an instant, as a UTC instant. */
    fun end(instantMs: Long, tz: TzOffset, rolloverHour: Int = DAY_ROLLOVER_HOUR): Long {
        val shift = tz(instantMs) * MINUTE_MS
        val local = instantMs - shift
        val midnight = local.floorDiv(DAY_MS) * DAY_MS
        var boundary = midnight + rolloverHour * HOUR_MS
        if (local >= boundary) boundary += DAY_MS
        return boundary + shift
    }
}

private const val CLOCK_START = 11
private const val CLOCK_END = 16

/** The local time of day (`HH:mm`) of an ISO instant in UTC, for the time zone of the device. */
fun localClock(isoUtc: String, tz: TzOffset): String {
    val instant = Iso.parse(isoUtc)
    return Iso.format(instant - tz(instant) * MINUTE_MS).substring(CLOCK_START, CLOCK_END)
}
