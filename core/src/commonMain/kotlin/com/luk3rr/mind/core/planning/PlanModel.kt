/*
 * Filename: planning/PlanModel.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.collections.CollectionRef

/** A subject as it is stored, deleted ones included (their place in the queue still matters). */
data class SubjectRow(
    val uid: String,
    val title: String,
    val rank: String,
    val workspaceUid: String?,
    val seenAt: String?,
    val completedAt: String?,
    val deleted: Boolean,
    /** What the identifiers of its cards start with; `null` while they have none. */
    val prefix: String? = null,
    val createdAt: String = "",
    /** When it was archived; `null` while it is not. */
    val deletedAt: String? = null,
)

/** Everything the planning database holds. */
data class PlanRows(
    val subjects: List<SubjectRow> = emptyList(),
    val currentUid: String? = null,
    val lanes: List<LaneRow> = emptyList(),
    val tasks: List<TaskRow> = emptyList(),
    val markers: List<MarkerRow> = emptyList(),
    val marks: List<MarkRow> = emptyList(),
    val tags: List<TagRow> = emptyList(),
)

/** A subject of the queue as a screen shows it. */
data class SubjectView(
    val uid: String,
    val title: String,
    /** How many study days ago the queue last moved on from it; `null` when it never did. */
    val daysSinceSeen: Int?,
    val current: Boolean,
    /** The workspace the subject leads to, while it is there. */
    val workspace: LinkedWorkspace? = null,
    /** The board of the subject. */
    val lanes: List<LaneView> = emptyList(),
    /** The identity across devices of the workspace the subject leads to, even when it is not on this device. */
    val workspaceUid: String? = null,
    /** The collections that hold the workspace the subject leads to. */
    val collectionUids: Set<String> = emptySet(),
    /** What the identifiers of its cards start with; `null` while they have none. */
    val prefix: String? = null,
) {
    val tasks: List<TaskView> get() = lanes.flatMap { it.tasks }
}

/** A workspace of this device a subject is linked to. */
data class LinkedWorkspace(val id: Int, val name: String)

/** The planning as the screens show it: the subjects still in the queue, in its order. */
data class PlanView(
    val queue: List<SubjectView> = emptyList(),
    /** Whether the app may change the planning now. */
    val writable: Boolean = false,
    /** The subjects concluded: out of the queue, with everything they have. */
    val concluded: List<SubjectView> = emptyList(),
    /** Whether this device shows the queue over the screens folded into one line. */
    val bandCollapsed: Boolean = false,
    /** The markers of what was done, the same for every subject. */
    val markers: List<MarkerView> = emptyList(),
    /** The study day, as `yyyy-mm-dd`, against which due dates are told. */
    val today: String = "",
    /** The collections of workspaces, which the subjects can be filtered by. */
    val collections: List<CollectionRef> = emptyList(),
    /** The identifiers of the archived cards, each with the uid of the card it names. */
    val archivedIds: Map<String, String> = emptyMap(),
    /** What was archived, which no board shows. */
    val archived: ArchivedPlan = ArchivedPlan(),
) {
    /** Every subject, those in the queue first. */
    val subjects: List<SubjectView> get() = queue + concluded

    fun subject(uid: String): SubjectView? = subjects.firstOrNull { it.uid == uid }

    val current: SubjectView? get() = queue.firstOrNull { it.current }

    /** The subject that comes after the current one; `null` when there is no other. */
    val next: SubjectView?
        get() {
            val at = queue.indexOfFirst { it.current }
            return if (at < 0 || queue.size < 2) null else queue[(at + 1) % queue.size]
        }
}

/** A subject that was archived. */
data class ArchivedSubject(val uid: String, val title: String, val prefix: String?, val archivedAt: String?)

/** A card that was archived, or that left with its archived subject. */
data class ArchivedTask(
    val uid: String,
    val id: String?,
    val title: String,
    val subjectUid: String,
    val subject: String,
    val lane: String,
    val parentUid: String?,
    val tags: List<String>,
    val archivedAt: String?,
)

/** What was archived in the plan. */
data class ArchivedPlan(val subjects: List<ArchivedSubject> = emptyList(), val tasks: List<ArchivedTask> = emptyList())

/** What it takes to go back from an advance. */
data class AdvanceUndo(val subjectUid: String, val title: String, val seenAt: String?)

/** The planning after an advance, and how to take it back. */
data class Advanced(val plan: PlanView, val undo: AdvanceUndo)
