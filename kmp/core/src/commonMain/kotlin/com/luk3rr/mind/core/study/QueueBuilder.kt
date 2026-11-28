/*
 * Filename: QueueBuilder.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.MixRequest
import com.luk3rr.mind.core.contract.StudyCounts
import com.luk3rr.mind.core.contract.Waiting
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.CardFilter
import com.luk3rr.mind.core.store.QueueRow
import com.luk3rr.mind.core.store.WorkspaceStore

/** The most candidates of one part of the queue the rotation looks at. */
internal const val MAX_MIX_CANDIDATES = 5000

/** A card of the queue, with the group it was taken from when the queue is mixed. */
internal data class QueuedCard(val itemId: Int, val mixKey: String?)

/** What a queue is asked for: how many cards, for when, and the options the person chose. */
internal class QueueRequest(
    val nowMs: Long,
    val filter: CardFilter = CardFilter(),
    val extraNew: Int = 0,
    val early: Boolean = false,
    val mix: MixRequest? = null,
    val limit: Int = 1,
)

/**
 * The cards to study, in the order of the TypeScript core: learning cards that are due, then reviews due before the
 * day ends, then new cards up to the daily limit. A learning card that is not due yet comes back when its time comes.
 */
internal class QueueBuilder(private val tz: TzOffset) {
    suspend fun queue(store: WorkspaceStore, request: QueueRequest): List<QueuedCard> {
        val end = Iso.format(StudyDay.end(request.nowMs, tz))
        val learningCutoff = if (request.early) end else Iso.format(request.nowMs)
        val pass = Pass(request)
        pass.fill(request.limit) { store.dueLearning(learningCutoff, request.filter, it) }
        pass.fill(request.limit - pass.cards.size) { store.dueReview(end, request.filter, it) }
        pass.fill(minOf(request.limit - pass.cards.size, allowance(store, request))) {
            store.unseen(request.filter, it)
        }
        return pass.cards
    }

    /** One walk over the parts of the queue: what was taken, and where a mixed rotation stopped. */
    private class Pass(private val request: QueueRequest) {
        val cards = mutableListOf<QueuedCard>()
        private val taken = mutableSetOf<Int>()
        private var lastKey = request.mix?.afterKey

        private fun keyOf(row: QueueRow): String =
            request.mix?.let { mixKeyOf(it.by, row.topicId, row.materialId) }.orEmpty()

        private fun add(row: QueueRow) {
            taken += row.itemId
            cards += QueuedCard(row.itemId, request.mix?.let { lastKey })
        }

        /** Takes up to [room] cards from a part of the queue; [rows] reads it, given how many rows to ask for. */
        suspend fun fill(room: Int, rows: suspend (Int) -> List<QueueRow>) {
            if (room <= 0) return
            if (request.mix == null) {
                rows(room + taken.size).filter { it.itemId !in taken }.take(room).forEach(::add)
                return
            }
            val pool = rows(MAX_MIX_CANDIDATES).filter { it.itemId !in taken }.toMutableList()
            repeat(room) {
                val chosen = pick(pool, ::keyOf, lastKey) ?: return
                pool.remove(chosen)
                lastKey = keyOf(chosen)
                add(chosen)
            }
        }
    }

    /** How many new cards may still be studied today: the daily limit plus what was asked, minus the new ones done. */
    private suspend fun allowance(store: WorkspaceStore, request: QueueRequest): Int {
        val day = StudyDay.of(request.nowMs, tz)
        return StudySettingsRules.read(store).newPerDay + request.extraNew - store.dayReviews(day).newStudied
    }

    /** The counts of the day: what is due, what is new and allowed, and what was done already. */
    suspend fun counts(store: WorkspaceStore, request: QueueRequest): StudyCounts {
        val queue =
            store.queueCounts(Iso.format(request.nowMs), Iso.format(StudyDay.end(request.nowMs, tz)), request.filter)
        val day = store.dayReviews(StudyDay.of(request.nowMs, tz))
        val newAvailable = minOf(queue.unseen, maxOf(allowance(store, request), 0))
        return StudyCounts(
            learning = queue.learning,
            review = queue.review,
            newAvailable = newAvailable,
            newWaiting = queue.unseen - newAvailable,
            reviewedToday = day.reviewed,
            newStudiedToday = day.newStudied,
            toStudy = queue.learning + queue.review + newAvailable,
        )
    }

    /** The learning cards due later today: how many, and when the first one is due; `null` when there are none. */
    suspend fun waiting(store: WorkspaceStore, request: QueueRequest): Waiting? {
        val due =
            store.waitingDue(Iso.format(request.nowMs), Iso.format(StudyDay.end(request.nowMs, tz)), request.filter)
        return due.firstOrNull()?.let { Waiting(due.size, it) }
    }
}
