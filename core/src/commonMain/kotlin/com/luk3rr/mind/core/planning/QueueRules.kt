/*
 * Filename: planning/QueueRules.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.clock.instantOf

private const val DAY_MS = 86_400_000L

/** The order of the queue; two devices may give the same rank, so the identifier settles it. */
private val ORDER = compareBy<SubjectRow>({ it.rank }, { it.uid })

private val SubjectRow.inQueue: Boolean get() = !deleted && completedAt == null

/** The rules of the queue, read from the stored rows. */
internal object QueueRules {
    /** The subjects in the queue, in order. */
    fun queue(rows: PlanRows): List<SubjectRow> = rows.subjects.filter { it.inQueue }.sortedWith(ORDER)

    /**
     * The current subject: the one the queue points to or, when that one left the queue, the next one after its place.
     * `null` only when the queue is empty.
     */
    fun current(rows: PlanRows): SubjectRow? {
        val queue = queue(rows)
        val pointed = rows.subjects.firstOrNull { it.uid == rows.currentUid }
        return when {
            pointed == null -> queue.firstOrNull()
            pointed.inQueue -> pointed
            else -> queue.firstOrNull { ORDER.compare(it, pointed) > 0 } ?: queue.firstOrNull()
        }
    }

    /** The subject after [subject] in the queue, which starts over at the end. */
    fun after(rows: PlanRows, subject: SubjectRow): SubjectRow {
        val queue = queue(rows)
        return queue.firstOrNull { ORDER.compare(it, subject) > 0 } ?: queue.first()
    }

    /** The rank that puts a subject at the end of the list. */
    fun lastRank(rows: PlanRows): String = Ranks.between(rows.subjects.maxOfOrNull { it.rank }, null)

    /** How many study days passed since [seenAt]. */
    fun daysSince(seenAt: String, nowMs: Long, tz: TzOffset): Int {
        fun dayOf(instant: Long) = instantOf("${StudyDay.of(instant, tz)}T00:00:00.000Z")
        return ((dayOf(nowMs) - dayOf(instantOf(seenAt))) / DAY_MS).toInt().coerceAtLeast(0)
    }

    fun view(rows: PlanRows, writable: Boolean, nowMs: Long, tz: TzOffset): PlanView {
        val current = current(rows)?.uid
        return PlanView(
            queue(rows).map { subject ->
                SubjectView(
                    subject.uid,
                    subject.title,
                    subject.seenAt?.let { daysSince(it, nowMs, tz) },
                    subject.uid == current,
                )
            },
            writable,
        )
    }
}
