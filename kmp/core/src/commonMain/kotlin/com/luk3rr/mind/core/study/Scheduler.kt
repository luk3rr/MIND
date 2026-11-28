/*
 * Filename: Scheduler.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

/** The rating of a review; the numbers are the ones stored and sent over the contract. */
@Suppress("MagicNumber")
enum class Rating(val value: Int) {
    AGAIN(1),
    HARD(2),
    GOOD(3),
    EASY(4),
    ;

    companion object {
        fun of(value: Int): Rating = entries.first { it.value == value }
    }
}

/** What the card state is: the numbers are those of `ts-fsrs` (`State`). */
object CardState {
    const val NEW = 0
    const val LEARNING = 1
    const val REVIEW = 2
    const val RELEARNING = 3
}

/** The scheduling state of one card, ready to be stored (`card_state`). */
data class CardSchedule(val fsrsJson: String, val due: String, val state: Int, val reps: Int, val lapses: Int)

/** FSRS scheduling behind a small interface of our own. Times are epoch milliseconds (UTC). */
interface Scheduler {
    /** Applies a rating and returns the new state; the input is never modified. */
    fun review(state: CardSchedule?, rating: Rating, nowMs: Long): CardSchedule

    /** Milliseconds until the card is due again for each rating, without saving anything. */
    fun preview(state: CardSchedule?, nowMs: Long): Map<Rating, Long>
}
