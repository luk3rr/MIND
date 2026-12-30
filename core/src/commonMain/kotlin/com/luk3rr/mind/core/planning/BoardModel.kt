/*
 * Filename: planning/BoardModel.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

/** What a lane means for the progress of a subject. */
enum class LaneState { TODO, DOING, DONE }

/** A lane as it is stored. */
data class LaneRow(
    val uid: String,
    val subjectUid: String,
    val title: String,
    val state: LaneState,
    val rank: String,
    val deleted: Boolean = false,
)

/** What a task has written on it besides its title. */
data class TaskNotes(
    val description: String = "",
    /** The due date, as `yyyy-mm-dd`. */
    val dueDate: String? = null,
    val parentUid: String? = null,
)

/** A task as it is stored. */
data class TaskRow(
    val uid: String,
    val subjectUid: String,
    val laneUid: String,
    val title: String,
    val rank: String,
    val deleted: Boolean = false,
    val notes: TaskNotes = TaskNotes(),
    /** The number on the board of its subject; `null` while the subject has no prefix. */
    val number: Int? = null,
    /** The places it had on other boards. */
    val former: List<CardPlace> = emptyList(),
    val createdAt: String = "",
    /** When it was archived; `null` while it is not. */
    val deletedAt: String? = null,
)

/** A marker of what was done on a task, such as "Teoria"; the markers are the same for every subject. */
data class MarkerRow(val uid: String, val title: String, val rank: String, val deleted: Boolean = false)

/** Whether a task has a marker; unchecking it marks the row as deleted. */
data class MarkRow(val taskUid: String, val markerUid: String, val deleted: Boolean = false)

/** A tag of a task; [key] is the tag in small letters, which makes it the same tag however it is typed. */
data class TagRow(val taskUid: String, val key: String, val title: String, val deleted: Boolean = false)

/** The tags and markers a task is to have; `null` leaves them as they are. */
data class TaskLabels(val taskUid: String, val tags: List<String>? = null, val markers: Set<String>? = null)

/** What the person says a task is: only the title is required. */
data class TaskDraft(
    val subjectUid: String,
    val laneUid: String,
    val title: String,
    /** The markers checked. */
    val markers: Set<String> = emptySet(),
    val description: String = "",
    val tags: List<String> = emptyList(),
    /** The due date chosen, as `yyyy-mm-dd`; empty for none. */
    val due: String = "",
    val parentUid: String? = null,
)

/** A lane of a board with its tasks, in their order. */
data class LaneView(val uid: String, val title: String, val state: LaneState, val tasks: List<TaskView> = emptyList())

/** The due date of a task; it is [overdue] when it [passed] and the task is not done. */
data class DueView(val date: String, val overdue: Boolean, val passed: Boolean = overdue)

/** Another task a task points to. */
data class TaskRef(val uid: String, val title: String, val id: String? = null)

/** A task as a screen shows it: [laneUid] is the lane it appears in. */
data class TaskView(
    val uid: String,
    val subjectUid: String,
    val laneUid: String,
    val title: String,
    /** The markers checked, among those there are. */
    val markers: Set<String> = emptySet(),
    val description: String = "",
    val tags: List<String> = emptyList(),
    val due: DueView? = null,
    val parent: TaskRef? = null,
    val children: Int = 0,
    val childrenDone: Int = 0,
    /** The number on the board, kept even while the subject has no prefix. */
    val number: Int? = null,
    /** The identifier, such as `PORT-12`. */
    val id: String? = null,
    /** The identifiers it had on other boards, which still find it. */
    val formerIds: List<String> = emptyList(),
    /** When it was made, as written; empty where it is not known. */
    val createdAt: String = "",
)

/** A marker as a screen shows it. */
data class MarkerView(val uid: String, val title: String)

/** Whether a task may be given [candidate] as its parent: one level only. [taskUid] is `null` for a new task. */
fun SubjectView.mayBeParent(candidate: TaskView, taskUid: String?): Boolean {
    val task = tasks.firstOrNull { it.uid == taskUid }
    return candidate.uid != taskUid && candidate.parent == null && (task == null || task.children == 0)
}
