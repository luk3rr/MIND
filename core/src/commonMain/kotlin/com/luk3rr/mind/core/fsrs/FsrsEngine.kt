/*
 * Filename: FsrsEngine.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.fsrs

import com.luk3rr.mind.core.study.CardState
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** A card as `ts-fsrs` keeps it. Times are epoch milliseconds (UTC). */
data class FsrsCard(
    val dueMs: Long,
    val stability: Double,
    val difficulty: Double,
    val scheduledDays: Int,
    val reps: Int,
    val lapses: Int,
    val learningSteps: Int,
    val state: Int,
    val lastReviewMs: Long?,
) {
    companion object {
        /** A card never studied (`createEmptyCard`). */
        fun empty(nowMs: Long): FsrsCard = FsrsCard(nowMs, 0.0, 0.0, 0, 0, 0, 0, CardState.NEW, null)
    }
}

/** The parameters the app tunes; the rest keeps the FSRS-6 default. */
data class FsrsParameters(
    val requestRetention: Double = DEFAULT_RETENTION,
    val maximumInterval: Int = DEFAULT_MAXIMUM_INTERVAL,
    val learningSteps: List<String> = listOf("1m", "10m"),
    val relearningSteps: List<String> = listOf("10m"),
    val enableFuzz: Boolean = false,
) {
    companion object {
        const val DEFAULT_RETENTION = 0.9
        const val DEFAULT_MAXIMUM_INTERVAL = 36500
    }
}

/**
 * The basic scheduler of `ts-fsrs` 6.0.0 (MIT, see `THIRD-PARTY-NOTICES.md`) with learning steps on and
 * the fuzz as an option, ported for one rating.
 * The fuzz uses a seeded generator in the original and is left for the study intent.
 */
class FsrsEngine(private val parameters: FsrsParameters = FsrsParameters()) {
    private val model = Fsrs6()

    /** The card after the review `rating` (1 to 4) made at `nowMs`. */
    fun next(card: FsrsCard, nowMs: Long, rating: Int): FsrsCard {
        require(rating in 1..4) { "Invalid grade $rating, expected 1-4" }
        val elapsed = elapsedDays(card, nowMs)
        val current = card.copy(lastReviewMs = nowMs, reps = card.reps + 1)
        val review = Review(card, current, nowMs, elapsed)
        return when (card.state) {
            CardState.NEW -> review.newState(rating)
            CardState.LEARNING, CardState.RELEARNING -> review.learningState(rating)
            else -> review.reviewState(rating)
        }
    }

    private fun elapsedDays(card: FsrsCard, nowMs: Long): Int {
        val last = card.lastReviewMs
        if (card.state == CardState.NEW || last == null) return 0
        return (nowMs.floorDiv(DAY_MS) - last.floorDiv(DAY_MS)).toInt()
    }

    private inner class Review(
        private val last: FsrsCard,
        private val current: FsrsCard,
        private val nowMs: Long,
        private val elapsedDays: Int,
    ) {
        private val steps = learningSteps(parameters, current.state, current.learningSteps)
        private val seed = "${nowMs}_${current.reps}_${Fuzz.jsNumber(last.difficulty * last.stability)}"

        fun newState(rating: Int): FsrsCard =
            applyLearningSteps(nextMemory(elapsedDays, rating), rating, CardState.LEARNING)

        fun learningState(rating: Int): FsrsCard =
            applyLearningSteps(nextMemory(elapsedDays, rating), rating, last.state)

        fun reviewState(rating: Int): FsrsCard {
            val retrievability = model.forgettingCurve(elapsedDays, current.stability)
            val again = nextMemory(elapsedDays, AGAIN, retrievability)
            val hard = nextMemory(elapsedDays, HARD, retrievability)
            val good = nextMemory(elapsedDays, GOOD, retrievability)
            val easy = nextMemory(elapsedDays, EASY, retrievability)
            val (hardDays, goodDays, easyDays) =
                scheduleDays(
                    listOf(interval(hard), interval(good), interval(easy)),
                    parameters.maximumInterval,
                )
            return when (rating) {
                AGAIN ->
                    applyLearningSteps(again, AGAIN, CardState.RELEARNING).let { it.copy(lapses = it.lapses + 1) }

                HARD -> graduated(hard, hardDays)

                GOOD -> graduated(good, goodDays)

                else -> graduated(easy, easyDays)
            }
        }

        private fun graduated(card: FsrsCard, days: Int): FsrsCard = card.copy(
            scheduledDays = days,
            dueMs = nowMs + days * DAY_MS,
            state = CardState.REVIEW,
            learningSteps = 0,
        )

        private fun interval(card: FsrsCard): Int {
            val base = model.nextInterval(card.stability, parameters.requestRetention)
            return Fuzz.interval(base.toDouble(), elapsedDays, parameters.maximumInterval, parameters.enableFuzz, seed)
        }

        /** The current card with the memory state of the review (`next_ds`). */
        private fun nextMemory(t: Int, rating: Int, retrievability: Double? = null): FsrsCard {
            val memory = model.step(Fsrs6.Memory(current.difficulty, current.stability), t, rating, retrievability)
            return current.copy(difficulty = memory.difficulty, stability = memory.stability)
        }

        private fun applyLearningSteps(next: FsrsCard, rating: Int, toState: Int): FsrsCard {
            val step = steps[rating]
            val minutes = jsRoundMinutes(max(0.0, step?.scheduledMinutes ?: 0.0))
            val nextStep = max(0, step?.nextStep ?: 0)
            return when {
                minutes > 0.0 && minutes < MINUTES_PER_DAY ->
                    next.copy(
                        learningSteps = nextStep,
                        scheduledDays = 0,
                        state = toState,
                        dueMs = nowMs + (minutes * MS_PER_MINUTE).toLong(),
                    )

                minutes >= MINUTES_PER_DAY ->
                    next.copy(
                        state = CardState.REVIEW,
                        learningSteps = nextStep,
                        dueMs = nowMs + (minutes * MS_PER_MINUTE).toLong(),
                        scheduledDays = floor(minutes / MINUTES_PER_DAY).toInt(),
                    )

                else -> {
                    val days = interval(next)
                    next.copy(
                        state = CardState.REVIEW,
                        learningSteps = 0,
                        scheduledDays = days,
                        dueMs = nowMs + days * DAY_MS,
                    )
                }
            }
        }
    }

    /** Minutes rounded to a second, like `Math.round(minutes * 60) / 60`. */
    private fun jsRoundMinutes(minutes: Double): Double = jsRound(minutes * SECONDS_PER_MINUTE) / SECONDS_PER_MINUTE

    private companion object {
        const val AGAIN = 1
        const val HARD = 2
        const val GOOD = 3
        const val EASY = 4
        const val DAY_MS = 86_400_000L
        const val MS_PER_MINUTE = 60_000.0
        const val MINUTES_PER_DAY = 1440.0
        const val SECONDS_PER_MINUTE = 60.0
    }
}

/** One step of the learning plan: when to see the card again and which step comes next. */
internal data class LearningStep(val scheduledMinutes: Double, val nextStep: Int)

private const val MINUTES_PER_HOUR = 60.0
private const val MINUTES_PER_DAY_STEP = 1440.0
private const val HARD_FACTOR = 1.5

/** `"10m"`, `"1h"` or `"2d"` in minutes. */
internal fun stepMinutes(step: String): Double {
    require(step.length >= 2) { "Invalid step value: $step" }
    val value = requireNotNull(step.dropLast(1).toDoubleOrNull()) { "Invalid step value: $step" }
    return when (step.last()) {
        'm' -> value
        'h' -> value * MINUTES_PER_HOUR
        'd' -> value * MINUTES_PER_DAY_STEP
        else -> throw IllegalArgumentException("Invalid step unit: $step, expected m/h/d")
    }
}

/** The schedule of each rating for the current step (`calculateLearningSteps`). */
internal fun learningSteps(parameters: FsrsParameters, state: Int, step: Int): Map<Int, LearningStep> {
    val steps =
        if (state == CardState.RELEARNING || state == CardState.REVIEW) {
            parameters.relearningSteps
        } else {
            parameters.learningSteps
        }
    if (steps.isEmpty() || step >= steps.size) return emptyMap()
    val unit = steps[max(0, step)]
    if (state == CardState.REVIEW) return mapOf(1 to LearningStep(stepMinutes(unit), 0))
    val first = stepMinutes(steps[0])
    val second = if (steps.size > 1) stepMinutes(steps[1]) else null
    val hard = if (second == null) first * HARD_FACTOR else (first + second) / 2.0
    val result = mutableMapOf(1 to LearningStep(first, 0), 2 to LearningStep(hard, step))
    val nextUnit = steps.getOrNull(step + 1)
    if (nextUnit != null) {
        val nextMinutes = if (step == 0 && second != null) second else stepMinutes(nextUnit)
        if (nextMinutes > 0.0) result[3] = LearningStep(nextMinutes, step + 1)
    }
    return result
}

/** Keeps the intervals of hard, good and easy apart by a day and under the maximum. */
internal fun scheduleDays(candidates: List<Int>, maximum: Int): List<Int> {
    val first = min(candidates[0], maximum)
    val second = min(max(candidates[1], if (first == 0) 0 else first + 1), maximum)
    val third = min(max(candidates[2], if (second == 0) 0 else second + 1), maximum)
    return listOf(first, second, third)
}
