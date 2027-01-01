/*
 * Filename: planning/TaskHistory.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** What happened to a card. */
enum class TaskEventKind { CREATED, MOVED, EDITED, ARCHIVED, RESTORED }

/** Who made a change: the person on a screen or an AI client. */
enum class ChangeOrigin { MANUAL, MCP }

/** What of a card an edit changed; never what was in it. */
enum class EditedField { TITLE, DESCRIPTION, DUE, PARENT, MARKERS, TAGS }

/** Where a card was: the lane, with the name and the meaning it had then. */
data class LaneSpot(val subjectUid: String, val laneUid: String, val lane: String, val state: LaneState)

/** One thing that happened to a card, at [at] (ISO instant). */
data class TaskEvent(
    val uid: String,
    val taskUid: String,
    val at: String,
    val kind: TaskEventKind,
    val origin: ChangeOrigin = ChangeOrigin.MANUAL,
    /** The AI client, when it said its name. */
    val client: String? = null,
    val from: LaneSpot? = null,
    val to: LaneSpot? = null,
    val fields: Set<EditedField> = emptySet(),
    /** The archived card a restored one is a copy of. */
    val previousUid: String? = null,
)

/** In the context of a call, says that what it changes in the planning is done by an AI client. */
class McpSource(val client: String? = null) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<McpSource>
}

/** The events of a change of the planning, told from the rows before and after it. */
internal object TaskHistory {
    private data class Card(
        val spot: LaneSpot,
        val title: String,
        val notes: TaskNotes,
        val markers: Set<String>,
        val tags: Set<String>,
    )

    /**
     * One event or two for each card the change touched: a move and an edit made together are two. [restored] maps the
     * uid of each copy made by restoring to the archived card it came from.
     */
    fun between(
        before: PlanRows,
        after: PlanRows,
        restored: Map<String, String>,
        at: String,
        source: McpSource?,
        newId: () -> String,
    ): List<TaskEvent> {
        val was = cards(before)
        val now = cards(after)
        val origin = if (source == null) ChangeOrigin.MANUAL else ChangeOrigin.MCP
        fun event(taskUid: String, kind: TaskEventKind) = TaskEvent(newId(), taskUid, at, kind, origin, source?.client)

        val events = mutableListOf<TaskEvent>()
        now.forEach { (uid, card) ->
            val old = was[uid]
            if (old == null) {
                val previous = restored[uid]
                val kind = if (previous == null) TaskEventKind.CREATED else TaskEventKind.RESTORED
                events += event(uid, kind).copy(to = card.spot, previousUid = previous)
                return@forEach
            }
            if (old.spot.subjectUid != card.spot.subjectUid || old.spot.laneUid != card.spot.laneUid) {
                events += event(uid, TaskEventKind.MOVED).copy(from = old.spot, to = card.spot)
            }
            val fields = changed(old, card)
            if (fields.isNotEmpty()) events += event(uid, TaskEventKind.EDITED).copy(fields = fields)
        }
        was.filterKeys { it !in now }.forEach { (uid, card) ->
            events += event(uid, TaskEventKind.ARCHIVED).copy(from = card.spot)
        }
        return events
    }

    /** Where each card that is there appears. */
    fun spots(rows: PlanRows): Map<String, LaneSpot> = cards(rows).mapValues { it.value.spot }

    private fun changed(old: Card, new: Card): Set<EditedField> = buildSet {
        if (old.title != new.title) add(EditedField.TITLE)
        if (old.notes.description != new.notes.description) add(EditedField.DESCRIPTION)
        if (old.notes.dueDate != new.notes.dueDate) add(EditedField.DUE)
        if (old.notes.parentUid != new.notes.parentUid) add(EditedField.PARENT)
        if (old.markers != new.markers) add(EditedField.MARKERS)
        if (old.tags != new.tags) add(EditedField.TAGS)
    }

    /** The cards that are there, each in the lane it appears in. */
    private fun cards(rows: PlanRows): Map<String, Card> {
        val subjects = rows.subjects.filter { !it.deleted }.map { it.uid }.toSet()
        val lanes = subjects.associateWith { BoardRules.lanes(rows, it) }
        val marks = rows.marks.filter { !it.deleted }.groupBy({ it.taskUid }, { it.markerUid })
        val tags = rows.tags.filter { !it.deleted }.groupBy({ it.taskUid }, { it.title })
        return rows.tasks.filter { !it.deleted && it.subjectUid in subjects }.mapNotNull { task ->
            val own = lanes.getValue(task.subjectUid)
            val lane = own.firstOrNull { it.uid == task.laneUid } ?: own.firstOrNull() ?: return@mapNotNull null
            task.uid to Card(
                LaneSpot(task.subjectUid, lane.uid, lane.title, lane.state),
                task.title,
                task.notes,
                marks[task.uid].orEmpty().toSet(),
                tags[task.uid].orEmpty().toSet(),
            )
        }.toMap()
    }
}
