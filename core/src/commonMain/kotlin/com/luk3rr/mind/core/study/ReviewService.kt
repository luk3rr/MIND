/*
 * Filename: ReviewService.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudyUndoOutput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.FsrsScheduler
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.ReviewLogRow
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The schedule of a card as `review_log.previous_state_json` keeps it: the same keys, in the same order. */
@Serializable
private data class StoredSchedule(val fsrsJson: String, val due: String, val state: Int, val reps: Int, val lapses: Int)

private const val NOT_STUDIABLE = "Só cards aprovados podem ser estudados."

/** Rating a card and taking the rating back. */
internal class ReviewService(private val clock: Clock, private val tz: TzOffset) {
    /**
     * Gives a rating to an approved card: the new schedule and a line in the review log are saved together,
     * so a failure leaves neither. The schedule comes from the FSRS port with the settings of the workspace.
     */
    suspend fun rate(store: WritableWorkspaceStore, input: StudyRateInput): Result<EmptyOutput> {
        val now = clock()
        val item =
            store.item(input.itemId)
                ?: return fail(ErrorCode.ITEM_NOT_FOUND, "Não existe item com id ${input.itemId}.")
        if (item.status != "approved" || item.kind != "card") return fail(ErrorCode.VALIDATION_ERROR, NOT_STUDIABLE)
        val previous = store.cardState(input.itemId)?.toSchedule()
        val updated = FsrsScheduler(parametersFrom(store.meta())).review(previous, Rating.of(input.rating), now)
        val moment = Iso.format(now)
        store.write {
            saveCardState(
                CardScheduleRow(
                    input.itemId,
                    updated.fsrsJson,
                    updated.due,
                    updated.state,
                    updated.reps,
                    updated.lapses,
                ),
                moment,
            )
            addReview(
                ReviewLogRow(
                    itemId = input.itemId,
                    rating = input.rating,
                    reviewedAt = moment,
                    previousStateJson = previous?.let(::encode),
                    durationMs = input.durationMs?.toLong(),
                    day = StudyDay.of(now, tz),
                ),
            )
        }
        return Result.Ok(EmptyOutput())
    }

    /**
     * Takes back the rating made on this device latest in time: the card returns to the schedule it had, or to new
     * when it had none, and the line leaves the review log. When the card was reviewed again elsewhere after it, only
     * the line leaves and the schedule stays. `itemId` is `null` when there was nothing to undo.
     */
    suspend fun undo(store: WritableWorkspaceStore): Result<StudyUndoOutput> {
        val undone =
            store.write {
                val last = lastReview() ?: return@write null
                if (!reviewedLater(last)) scheduleBefore(last)
                deleteReview(checkNotNull(last.id))
                last.itemId
            }
        return Result.Ok(StudyUndoOutput(undone))
    }

    /** Puts the card of [review] back to what it was before it. */
    private fun WorkspaceWriter.scheduleBefore(review: ReviewLogRow) {
        val previous = review.previousStateJson
        if (previous == null) {
            deleteCardState(review.itemId)
            return
        }
        val before = Json.decodeFromString<StoredSchedule>(previous)
        restoreCardState(
            CardScheduleRow(review.itemId, before.fsrsJson, before.due, before.state, before.reps, before.lapses),
        )
    }

    private fun encode(schedule: CardSchedule): String = Json.encodeToString(
        StoredSchedule.serializer(),
        StoredSchedule(schedule.fsrsJson, schedule.due, schedule.state, schedule.reps, schedule.lapses),
    )
}
