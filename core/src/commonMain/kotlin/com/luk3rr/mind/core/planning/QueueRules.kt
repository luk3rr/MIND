/*
 * Filename: planning/QueueRules.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.clock.instantOf
import com.luk3rr.mind.core.collections.CollectionRef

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

    /** The subjects concluded, in the order of the list. */
    fun concluded(rows: PlanRows): List<SubjectRow> =
        rows.subjects.filter { !it.deleted && it.completedAt != null }.sortedWith(ORDER)

    /** The ranks that move a subject one place up or down the queue; empty when it cannot move that way. */
    fun moved(rows: PlanRows, subjectUid: String, up: Boolean): Map<String, String> =
        Ranks.moved(queue(rows).map { it.uid to it.rank }, subjectUid, up)

    /** How many study days passed since [seenAt]. */
    fun daysSince(seenAt: String, nowMs: Long, tz: TzOffset): Int {
        fun dayOf(instant: Long) = instantOf("${StudyDay.of(instant, tz)}T00:00:00.000Z")
        return ((dayOf(nowMs) - dayOf(instantOf(seenAt))) / DAY_MS).toInt().coerceAtLeast(0)
    }

    private fun collectionsOf(subject: SubjectRow, collections: List<CollectionRef>): Set<String> =
        subject.workspaceUid?.let { uid ->
            collections.filter { uid in it.workspaceUids }.mapTo(mutableSetOf()) { it.uid }
        }
            .orEmpty()

    fun view(rows: PlanRows, context: ViewContext): PlanView {
        val current = current(rows)?.uid
        val today = StudyDay.of(context.nowMs, context.tz)
        fun viewOf(subject: SubjectRow) = SubjectView(
            subject.uid,
            subject.title,
            subject.seenAt?.let { daysSince(it, context.nowMs, context.tz) },
            subject.uid == current,
            subject.workspaceUid?.let(context.workspaces::get),
            BoardRules.board(rows, subject.uid, today),
            subject.workspaceUid,
            collectionsOf(subject, context.collections),
            subject.prefix,
        )
        return PlanView(
            queue(rows).map(::viewOf),
            context.writable,
            concluded(rows).map(::viewOf),
            context.bandCollapsed,
            BoardRules.markers(rows).map { MarkerView(it.uid, it.title) },
            today,
            context.collections,
            archivedIds(rows),
            archived(rows),
        )
    }

    private fun archived(rows: PlanRows): ArchivedPlan {
        val subjects = rows.subjects.associateBy { it.uid }
        val lanes = rows.lanes.associate { it.uid to it.title }
        val tags = rows.tags.filter { !it.deleted }.groupBy { it.taskUid }
        val tasks = rows.tasks.mapNotNull { task ->
            val subject = subjects[task.subjectUid] ?: return@mapNotNull null
            if (!task.deleted && !subject.deleted) return@mapNotNull null
            ArchivedTask(
                task.uid,
                CardIds.format(subject.prefix, task.number),
                task.title,
                subject.uid,
                subject.title,
                lanes[task.laneUid].orEmpty(),
                task.notes.parentUid,
                tags[task.uid].orEmpty().map { it.title },
                task.deletedAt ?: subject.deletedAt,
            )
        }
        val gone = rows.subjects.filter { it.deleted }.sortedWith(ORDER)
        return ArchivedPlan(gone.map { ArchivedSubject(it.uid, it.title, it.prefix, it.deletedAt) }, tasks)
    }

    private fun archivedIds(rows: PlanRows): Map<String, String> {
        val prefixes = rows.subjects.filter { !it.deleted }.associate { it.uid to it.prefix }
        return rows.tasks.filter { it.deleted }.mapNotNull { task ->
            CardIds.format(prefixes[task.subjectUid], task.number)?.let { it to task.uid }
        }.toMap()
    }
}

/** What the view needs besides the rows. */
internal data class ViewContext(
    val writable: Boolean,
    val nowMs: Long,
    val tz: TzOffset,
    /** The workspaces of this device by their identifier across devices. */
    val workspaces: Map<String, LinkedWorkspace> = emptyMap(),
    val bandCollapsed: Boolean = false,
    /** The collections of workspaces. */
    val collections: List<CollectionRef> = emptyList(),
)
