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
    val stoppedAt: String = "",
    /** What to review; the review is pending while there is text here. */
    val review: String = "",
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
)

/** A marker of what was done on a task, such as "Teoria"; the markers are the same for every subject. */
data class MarkerRow(val uid: String, val title: String, val rank: String, val deleted: Boolean = false)

/** Whether a task has a marker; unchecking it marks the row as deleted. */
data class MarkRow(val taskUid: String, val markerUid: String, val deleted: Boolean = false)

/** A tag of a task; [key] is the tag in small letters, which makes it the same tag however it is typed. */
data class TagRow(val taskUid: String, val key: String, val title: String, val deleted: Boolean = false)

/** What the person says a task is: only the title is required. */
data class TaskDraft(
    val subjectUid: String,
    val laneUid: String,
    val title: String,
    /** The markers checked. */
    val markers: Set<String> = emptySet(),
    val stoppedAt: String = "",
    val review: String = "",
    val tags: List<String> = emptyList(),
    /** The due date as it was typed, `dd/mm/aaaa`; empty for none. */
    val due: String = "",
    val parentUid: String? = null,
)

/** A lane of a board with its tasks, in their order. */
data class LaneView(val uid: String, val title: String, val state: LaneState, val tasks: List<TaskView> = emptyList())

/** The due date of a task; it is [overdue] when it [passed] and the task is not done. */
data class DueView(val date: String, val overdue: Boolean, val passed: Boolean = overdue)

/** Another task a task points to. */
data class TaskRef(val uid: String, val title: String)

/** A task as a screen shows it: [laneUid] is the lane it appears in. */
data class TaskView(
    val uid: String,
    val subjectUid: String,
    val laneUid: String,
    val title: String,
    /** The markers checked, among those there are. */
    val markers: Set<String> = emptySet(),
    val stoppedAt: String = "",
    val review: String = "",
    val tags: List<String> = emptyList(),
    val due: DueView? = null,
    val parent: TaskRef? = null,
    val children: Int = 0,
    val childrenDone: Int = 0,
) {
    val reviewPending: Boolean get() = review.isNotBlank()
}

/** A marker as a screen shows it. */
data class MarkerView(val uid: String, val title: String)

/** What it takes to bring back a review marked as done. */
data class ReviewUndo(val taskUid: String, val title: String, val note: String)

/** The planning after a review was marked as done, and how to take it back. */
data class Reviewed(val plan: PlanView, val undo: ReviewUndo)

/** Whether a task may be given [candidate] as its parent: one level only. [taskUid] is `null` for a new task. */
fun SubjectView.mayBeParent(candidate: TaskView, taskUid: String?): Boolean {
    val task = tasks.firstOrNull { it.uid == taskUid }
    return candidate.uid != taskUid && candidate.parent == null && (task == null || task.children == 0)
}
