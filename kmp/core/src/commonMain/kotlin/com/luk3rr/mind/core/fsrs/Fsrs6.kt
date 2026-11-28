/*
 * Filename: Fsrs6.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.fsrs

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The FSRS-6 model, ported from `ts-fsrs` 6.0.0 (MIT, `models/fsrs-6`; see `THIRD-PARTY-NOTICES.md`):
 * the same formulas and the same rounding, so a card gets the same stability and difficulty as in the
 * TypeScript core.
 */
internal class Fsrs6(
    private val weights: List<Double> = DEFAULT_WEIGHTS,
    private val enableShortTerm: Boolean = true,
) {
    private val decay: Double = -weights[DECAY_INDEX]
    private val factor: Double = roundTo(exp(ln(DESIRED_RETENTION_AT_FACTOR) / decay) - 1.0, DIGITS)

    /** Probability of recalling the card after `elapsedDays`. */
    fun forgettingCurve(elapsedDays: Int, stability: Double): Double =
        roundTo((1.0 + factor * elapsedDays / stability).pow(decay), DIGITS)

    private fun initStability(rating: Int): Double = clamp(weights[rating - 1], S_MIN, S_MAX)

    private fun initDifficulty(rating: Int): Double = roundTo(weights[4] - exp((rating - 1) * weights[5]) + 1.0, DIGITS)

    /** The interval in days that gives the desired retention. */
    fun nextInterval(stability: Double, desiredRetention: Double): Int {
        require(desiredRetention > 0.0 && desiredRetention <= 1.0) { "Desired retention must be in (0,1]" }
        val days = jsRound(stability / factor * (desiredRetention.pow(1.0 / decay) - 1.0))
        return max(days, 1.0).toInt()
    }

    private fun linearDamping(deltaD: Double, oldD: Double): Double = roundTo(deltaD * (10.0 - oldD) / 9.0, DIGITS)

    private fun meanReversion(initial: Double, current: Double): Double =
        roundTo(weights[7] * initial + (1.0 - weights[7]) * current, DIGITS)

    private fun nextDifficulty(d: Double, rating: Int): Double {
        val deltaD = -weights[6] * (rating - 3)
        val nextD = d + linearDamping(deltaD, d)
        return clamp(meanReversion(initDifficulty(EASY), nextD), D_MIN, D_MAX)
    }

    private fun nextRecallStability(d: Double, s: Double, r: Double, rating: Int): Double {
        val hardPenalty = if (rating == HARD) weights[15] else 1.0
        val easyBound = if (rating == EASY) weights[16] else 1.0
        val grown =
            s * (
                1.0 + exp(weights[8]) * (11.0 - d) * s.pow(-weights[9]) * (exp((1.0 - r) * weights[10]) - 1.0) *
                    hardPenalty * easyBound
                )
        return roundTo(clamp(grown, S_MIN, S_MAX), DIGITS)
    }

    private fun nextForgetStability(d: Double, s: Double, r: Double): Double = roundTo(
        clamp(
            weights[11] * d.pow(-weights[12]) * ((s + 1.0).pow(weights[13]) - 1.0) * exp((1.0 - r) * weights[14]),
            S_MIN,
            S_MAX,
        ),
        DIGITS,
    )

    private fun nextShortTermStability(s: Double, rating: Int): Double {
        val increase = s.pow(-weights[19]) * exp(weights[17] * (rating - 3 + weights[18]))
        val masked = if (rating >= HARD) max(increase, 1.0) else increase
        return roundTo(clamp(s * masked, S_MIN, S_MAX), DIGITS)
    }

    /** The memory state after a review; `retrievability` is computed when it is not given. */
    fun step(memory: Memory, elapsedDays: Int, rating: Int, retrievability: Double? = null): Memory {
        require(elapsedDays >= 0) { "Invalid elapsed days $elapsedDays" }
        require(rating in AGAIN..EASY) { "Invalid rating $rating" }
        val (d, s) = memory
        if (d == 0.0 && s == 0.0) {
            return Memory(clamp(initDifficulty(rating), D_MIN, D_MAX), initStability(rating))
        }
        require(d >= 1.0 && s >= S_MIN) { "Invalid memory state difficulty=$d stability=$s" }
        val r = retrievability ?: forgettingCurve(elapsedDays, s)
        val newStability =
            when {
                elapsedDays == 0 && enableShortTerm -> nextShortTermStability(s, rating)

                rating == AGAIN -> {
                    val afterFail = nextForgetStability(d, s, r)
                    val (w17, w18) = if (enableShortTerm) weights[17] to weights[18] else 0.0 to 0.0
                    clamp(roundTo(s / exp(w17 * w18), DIGITS), S_MIN, afterFail)
                }

                else -> nextRecallStability(d, s, r, rating)
            }
        return Memory(nextDifficulty(d, rating), newStability)
    }

    /** Difficulty and stability of a card. */
    data class Memory(val difficulty: Double, val stability: Double)

    companion object {
        const val AGAIN = 1
        const val HARD = 2
        const val EASY = 4
        private const val DECAY_INDEX = 20
        private const val DIGITS = 8
        private const val DESIRED_RETENTION_AT_FACTOR = 0.9
        private const val S_MIN = 0.001
        private const val S_MAX = 36500.0
        private const val D_MIN = 1.0
        private const val D_MAX = 10.0

        /** The default parameters of FSRS-6. */
        val DEFAULT_WEIGHTS: List<Double> =
            listOf(
                0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666,
                0.796, 1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542,
            )
    }
}

/** `Math.round` of JavaScript: halves round up, unlike the banker's rounding of Kotlin. */
internal fun jsRound(value: Double): Double = floor(value + 0.5)

internal fun roundTo(value: Double, decimals: Int): Double {
    val factor = 10.0.pow(decimals)
    return jsRound(value * factor) / factor
}

internal fun clamp(value: Double, low: Double, high: Double): Double = min(max(value, low), high)
