/*
 * Filename: Fuzz.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.fsrs

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * The deterministic fuzz of `ts-fsrs` 6.0.0 (MIT, see `THIRD-PARTY-NOTICES.md`): a long interval is moved
 * a few days, by a random draw seeded with the review time, the repetition and the memory state, so the
 * same review always gets the same interval.
 */
internal object Fuzz {
    private const val MIN_FUZZED_INTERVAL = 2.5
    private const val MIN_INTERVAL = 2
    private const val FNV_OFFSET = 2_166_136_261L
    private const val FNV_PRIME = 16_777_619
    private const val MULBERRY_STEP = 1_831_565_813
    private const val TWO_POW_32 = 4_294_967_296.0
    private const val MAX_PLAIN = 1e15

    private data class Range(val start: Double, val end: Double, val factor: Double)

    private val ranges =
        listOf(
            Range(2.5, 7.0, 0.15),
            Range(7.0, 20.0, 0.1),
            Range(20.0, Double.POSITIVE_INFINITY, 0.05),
        )

    /** The interval in days after the fuzz; without fuzz (or under 2.5 days) it is only rounded. */
    fun interval(interval: Double, elapsedDays: Int, maximum: Int, enabled: Boolean, seed: String): Int {
        if (!enabled || interval < MIN_FUZZED_INTERVAL) return jsRound(interval).toInt()
        val (low, high) = range(interval, elapsedDays, maximum)
        val factor = mulberry32(fnv1a32(seed))
        return floor(factor * (high - low + 1) + low).toInt()
    }

    private fun range(interval: Double, elapsedDays: Int, maximum: Int): Pair<Int, Int> {
        var delta = 1.0
        for (range in ranges) delta += range.factor * max(min(interval, range.end) - range.start, 0.0)
        val capped = min(interval, maximum.toDouble())
        var low = max(MIN_INTERVAL, jsRound(capped - delta).toInt())
        val high = min(jsRound(capped + delta).toInt(), maximum)
        if (capped > elapsedDays) low = max(low, elapsedDays + 1)
        return min(low, high) to high
    }

    private fun fnv1a32(text: String): Int {
        var hash = FNV_OFFSET.toInt()
        for (char in text) {
            hash = hash xor char.code
            hash *= FNV_PRIME
        }
        return hash
    }

    /** The first number of the Mulberry32 generator, in [0, 1). */
    private fun mulberry32(seed: Int): Double {
        val a = seed + MULBERRY_STEP
        var t = (a xor (a ushr 15)) * (a or 1)
        t = t xor (t + (t xor (t ushr 7)) * (t or 61))
        return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL) / TWO_POW_32
    }

    /** `String(number)` of JavaScript for the values the seed uses: whole numbers without a fraction. */
    fun jsNumber(value: Double): String =
        if (value == floor(value) && abs(value) < MAX_PLAIN) value.toLong().toString() else value.toString()
}
