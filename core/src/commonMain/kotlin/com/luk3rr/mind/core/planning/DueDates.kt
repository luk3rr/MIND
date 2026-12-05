/*
 * Filename: planning/DueDates.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.fsrs.Iso

private const val DATE_LENGTH = 10

/** Due dates as they are stored, `yyyy-mm-dd`, and as the person reads them, `dd/mm/aaaa`. */
object DueDates {
    /** Whether [date] is a day of the calendar, written as it is stored. */
    // A day past the end of its month would roll into the next one.
    fun isDay(date: String): Boolean =
        runCatching { Iso.format(Iso.parse("${date}T00:00:00.000Z")).take(DATE_LENGTH) }.getOrNull() == date

    /** A stored date as the person reads it. */
    fun written(date: String): String = date.split('-').reversed().joinToString("/")
}
