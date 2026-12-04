/*
 * Filename: Intervals.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import kotlin.math.floor
import kotlin.math.max

private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3_600
private const val SECONDS_PER_DAY = 86_400
private const val DAYS_PER_MONTH = 30
private const val DAYS_PER_YEAR = 365
private const val MS_PER_SECOND = 1_000.0
private const val TENTHS = 10
private const val HALF = 0.5
private const val ONE_AND_A_HALF_YEARS = 1.5
private const val EVEN = 2L

/** "1 min", "10 min", "3 h", "3 d", "2 meses", "1,2 anos": a wait in milliseconds, as the app shows it. */
fun formatInterval(milliseconds: Long): String {
    val seconds = max(floor(milliseconds / MS_PER_SECOND), 0.0).toLong()
    return when {
        seconds < SECONDS_PER_MINUTE -> "< 1 min"
        seconds < SECONDS_PER_HOUR -> "${pyRound(seconds.toDouble() / SECONDS_PER_MINUTE)} min"
        seconds < SECONDS_PER_DAY -> "${pyRound(seconds.toDouble() / SECONDS_PER_HOUR)} h"
        else -> days(pyRound(seconds.toDouble() / SECONDS_PER_DAY))
    }
}

private fun days(days: Long): String = when {
    days < DAYS_PER_MONTH -> "$days d"

    days < DAYS_PER_YEAR -> {
        val months = max(pyRound(days.toDouble() / DAYS_PER_MONTH), 1L)
        "$months " + if (months == 1L) "mês" else "meses"
    }

    else -> years(days.toDouble() / DAYS_PER_YEAR)
}

/** One decimal with a comma, like `toFixed(1)` and a replace; JavaScript rounds the halves up. */
private fun years(years: Double): String {
    val tenths = floor(years * TENTHS + HALF).toLong()
    val text = "${tenths / TENTHS},${tenths % TENTHS}"
    return text + if (years < ONE_AND_A_HALF_YEARS && text == "1,0") " ano" else " anos"
}

/** Python's `round` (halves to even) for non-negative numbers, as the TypeScript core does. */
private fun pyRound(value: Double): Long {
    val whole = floor(value)
    val diff = value - whole
    val base = whole.toLong()
    return when {
        diff < HALF -> base
        diff > HALF -> base + 1
        base % EVEN == 0L -> base
        else -> base + 1
    }
}
