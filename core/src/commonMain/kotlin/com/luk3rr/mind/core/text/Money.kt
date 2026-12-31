/*
 * Filename: Money.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.text

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

private const val CENT_DECIMALS = 2
private const val FINE_DECIMALS = 4
private const val MAX_DECIMALS = 12
private const val BASE = 10.0

/** "US$ 1,23" for 1.2345; "US$ 0,0004" for 0.0004, since a cost is never shown as zero when it is not. */
fun dollars(value: Double): String = money(value, CENT_DECIMALS)

/** "US$ 0,0123": the small amounts of a generation, with at least four decimals. */
fun fineDollars(value: Double): String = money(value, FINE_DECIMALS)

/**
 * Writes [value] with [decimals] places. A value too small for them gets two significant digits instead, without
 * trailing zeros, and one too small even for [MAX_DECIMALS] is written as less than the smallest of them.
 */
private fun money(value: Double, decimals: Int): String {
    val size = abs(value)
    var places = decimals
    if (size > 0 && size < BASE.pow(-decimals)) {
        while (places < MAX_DECIMALS && size * BASE.pow(places) < BASE) places++
    }
    val units = (size * BASE.pow(places)).roundToLong()
    if (units == 0L && size > 0) return "< US$ ${written(1, MAX_DECIMALS)}"
    var digits = written(units, places)
    var spare = places - decimals
    while (spare > 0 && digits.endsWith('0')) {
        digits = digits.dropLast(1)
        spare--
    }
    return "US$ ${if (value < 0 && units > 0) "-" else ""}$digits"
}

private fun written(units: Long, places: Int): String {
    val text = units.toString().padStart(places + 1, '0')
    return "${text.dropLast(places)},${text.takeLast(places)}"
}
