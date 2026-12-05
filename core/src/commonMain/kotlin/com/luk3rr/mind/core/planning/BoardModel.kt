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

/** A task as it is stored. */
data class TaskRow(
    val uid: String,
    val subjectUid: String,
    val laneUid: String,
    val title: String,
    val rank: String,
    val deleted: Boolean = false,
)

/** What the person says a task is: only the title is required. */
data class TaskDraft(val subjectUid: String, val laneUid: String, val title: String)

/** A lane of a board with its tasks, in their order. */
data class LaneView(val uid: String, val title: String, val state: LaneState, val tasks: List<TaskView> = emptyList())

/** A task as a screen shows it: [laneUid] is the lane it appears in. */
data class TaskView(val uid: String, val subjectUid: String, val laneUid: String, val title: String)
