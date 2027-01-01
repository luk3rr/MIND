/*
 * Filename: StudyDays.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.metrics

import com.luk3rr.mind.core.fsrs.Iso

private const val DAY_MS = 86_400_000L
private const val DATE_LENGTH = 10
private const val WEEK = 7

/** 1970-01-01 was a Thursday, three days after a Monday. */
private const val EPOCH_AFTER_MONDAY = 3

/** The days since 1970 of a date written `yyyy-mm-dd`. */
fun dayNumber(date: String): Long = Iso.parse("${date}T12:00:00.000Z").floorDiv(DAY_MS)

/** The date, `yyyy-mm-dd`, of a number of days since 1970. */
fun dateOf(number: Long): String = Iso.format(number * DAY_MS + DAY_MS / 2).substring(0, DATE_LENGTH)

fun plusDays(date: String, days: Int): String = dateOf(dayNumber(date) + days)

/** How many days from [from] to [to], zero for the same day. */
fun daysBetween(from: String, to: String): Int = (dayNumber(to) - dayNumber(from)).toInt()

/** The Monday of the week of a date. */
fun weekStart(date: String): String {
    val number = dayNumber(date)
    return dateOf(number - (number + EPOCH_AFTER_MONDAY).mod(WEEK.toLong()))
}
