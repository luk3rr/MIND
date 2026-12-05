/*
 * Filename: planning/CalendarMonth.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.fsrs.Iso

private const val DAY_MS = 86_400_000L
private const val MONTHS = 12
private const val WEEK = 7

/** 1970-01-01 was a Thursday, the fifth day of a week that starts on Sunday. */
private const val EPOCH_WEEKDAY = 4
private const val YEAR_END = 4
private const val MONTH_START = 5
private const val MONTH_END = 7
private const val YEAR_DIGITS = 4
private const val EPOCH_YEAR = 1970

private val NAMES = listOf(
    "janeiro", "fevereiro", "março", "abril", "maio", "junho",
    "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
)

/** A month as a calendar shows it, to choose a day of it; [month] goes from 1 to 12. */
data class CalendarMonth(val year: Int, val month: Int) {
    val title: String get() = "${NAMES[month - 1]} de $year"

    /** How many cells of the first week come before the first day, in weeks that start on Sunday. */
    val leading: Int get() = (epochDay(date(1)) + EPOCH_WEEKDAY).mod(WEEK.toLong()).toInt()

    val days: Int get() = (epochDay(next().date(1)) - epochDay(date(1))).toInt()

    /** A day of this month as it is stored, `yyyy-mm-dd`. */
    fun date(day: Int): String = year.toString().padStart(YEAR_DIGITS, '0') + "-" +
        month.toString().padStart(2, '0') + "-" + day.toString().padStart(2, '0')

    fun previous(): CalendarMonth = if (month == 1) CalendarMonth(year - 1, MONTHS) else copy(month = month - 1)

    fun next(): CalendarMonth = if (month == MONTHS) CalendarMonth(year + 1, 1) else copy(month = month + 1)

    private fun epochDay(date: String) = Iso.parse("${date}T00:00:00.000Z").floorDiv(DAY_MS)

    companion object {
        /** The month of a stored date; January 1970 when there is none to go by. */
        fun of(date: String): CalendarMonth = if (DueDates.isDay(date)) {
            CalendarMonth(date.take(YEAR_END).toInt(), date.substring(MONTH_START, MONTH_END).toInt())
        } else {
            CalendarMonth(EPOCH_YEAR, 1)
        }
    }
}
