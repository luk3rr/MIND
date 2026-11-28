/*
 * Filename: FsrsScheduler.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.fsrs

import com.luk3rr.mind.core.study.CardSchedule
import com.luk3rr.mind.core.study.CardState
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.core.study.Scheduler
import kotlin.math.max

/**
 * The scheduler of the app over the FSRS-6 port. It keeps the bookkeeping of the TypeScript
 * `Scheduler`: `reps` grows by one per review and `lapses` only when a card in review is forgotten.
 */
class FsrsScheduler(parameters: FsrsParameters = FsrsParameters()) : Scheduler {
    private val engine = FsrsEngine(parameters)

    override fun review(state: CardSchedule?, rating: Rating, nowMs: Long): CardSchedule {
        val card = state?.let { FsrsCardJson.parse(it.fsrsJson) } ?: FsrsCard.empty(nowMs)
        val wasReview = card.state == CardState.REVIEW
        val updated = engine.next(card, nowMs, rating.value)
        val lapses = (state?.lapses ?: 0) + if (rating == Rating.AGAIN && wasReview) 1 else 0
        return CardSchedule(
            fsrsJson = FsrsCardJson.serialize(updated),
            due = Iso.format(updated.dueMs),
            state = updated.state,
            reps = (state?.reps ?: 0) + 1,
            lapses = lapses,
        )
    }

    override fun preview(state: CardSchedule?, nowMs: Long): Map<Rating, Long> =
        Rating.entries.associateWith { rating ->
            val due = Iso.parse(review(state, rating, nowMs).due)
            max(due - nowMs, 0L)
        }
}
