/*
 * Filename: planning/PlanModel.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

/** What a lane means for the progress of a subject. */
enum class LaneState { TODO, DOING, DONE }

/** A subject as it is stored, deleted ones included (their place in the queue still matters). */
data class SubjectRow(
    val uid: String,
    val title: String,
    val rank: String,
    val workspaceUid: String?,
    val seenAt: String?,
    val completedAt: String?,
    val deleted: Boolean,
)

/** A lane to be made. */
data class NewLane(val uid: String, val subjectUid: String, val title: String, val state: LaneState, val rank: String)

/** Everything the planning database holds. */
data class PlanRows(val subjects: List<SubjectRow> = emptyList(), val currentUid: String? = null)

/** A subject of the queue as a screen shows it. */
data class SubjectView(
    val uid: String,
    val title: String,
    /** How many study days ago the queue last moved on from it; `null` when it never did. */
    val daysSinceSeen: Int?,
    val current: Boolean,
)

/** The planning as the screens show it: the subjects still in the queue, in its order. */
data class PlanView(
    val queue: List<SubjectView> = emptyList(),
    /** Whether the app may change the planning now. */
    val writable: Boolean = false,
) {
    val current: SubjectView? get() = queue.firstOrNull { it.current }

    /** The subject that comes after the current one; `null` when there is no other. */
    val next: SubjectView?
        get() {
            val at = queue.indexOfFirst { it.current }
            return if (at < 0 || queue.size < 2) null else queue[(at + 1) % queue.size]
        }
}

/** What it takes to go back from an advance. */
data class AdvanceUndo(val subjectUid: String, val title: String, val seenAt: String?)

/** The planning after an advance, and how to take it back. */
data class Advanced(val plan: PlanView, val undo: AdvanceUndo)
