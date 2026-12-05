/*
 * Filename: planning/DueDates.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.fsrs.Iso

private val WRITTEN = Regex("""(\d{1,2})/(\d{1,2})/(\d{4})""")
private const val DATE_LENGTH = 10

/** Due dates as the person writes them, `dd/mm/aaaa`, and as they are stored, `yyyy-mm-dd`. */
object DueDates {
    /** The date written in [text]; `null` when it is not a day of the calendar. */
    fun read(text: String): String? {
        val (day, month, year) = WRITTEN.matchEntire(text)?.destructured ?: return null
        val date = "$year-${month.padStart(2, '0')}-${day.padStart(2, '0')}"
        // A day past the end of its month would roll into the next one.
        return date.takeIf {
            runCatching { Iso.format(Iso.parse("${it}T00:00:00.000Z")).take(DATE_LENGTH) }.getOrNull() == it
        }
    }

    /** A stored date as the person writes it. */
    fun written(date: String): String = date.split('-').reversed().joinToString("/")
}
