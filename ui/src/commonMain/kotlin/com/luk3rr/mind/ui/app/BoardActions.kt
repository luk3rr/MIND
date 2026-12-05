/*
 * Filename: BoardActions.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.BoardApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.planning.TaskView

/** The task being written in its dialog; [taskUid] is `null` for a new one. */
class TaskEditor(val taskUid: String?, subjectUid: String, laneUid: String, title: String) {
    var subjectUid by mutableStateOf(subjectUid)
        private set
    var laneUid by mutableStateOf(laneUid)
    var title by mutableStateOf(title)

    /** Whether the deletion of the task waits to be confirmed. */
    var deleting by mutableStateOf(false)

    /** Takes the task to a lane of another subject. */
    fun moveTo(subjectUid: String, laneUid: String) {
        this.subjectUid = subjectUid
        this.laneUid = laneUid
    }

    fun draft() = TaskDraft(subjectUid, laneUid, title)
}

/** The lanes of a subject being organized, with where the tasks of a deleted one go. */
class LaneOrganizer(val subjectUid: String) {
    var destinationUid: String? by mutableStateOf(null)

    /** The lane whose deletion waits to be confirmed. */
    var deleting: String? by mutableStateOf(null)
}

/** What the person does on the boards: tasks and lanes, and the dialogs where they are written. */
@Suppress("TooManyFunctions") // a state holder: one small function per thing the person can do
class BoardActions(
    private val api: BoardApi,
    /** Runs one change of the planning; `true` when it was made. */
    private val change: suspend (suspend () -> Result<PlanView>) -> Boolean,
    /** Forgets the problem shown, so that a dialog opens clean. */
    private val quiet: () -> Unit,
) {
    var editor: TaskEditor? by mutableStateOf(null)
        private set

    var lanes: LaneOrganizer? by mutableStateOf(null)
        private set

    val dialogOpen: Boolean get() = editor != null || lanes != null

    fun newTask(subjectUid: String, laneUid: String) = edit(TaskEditor(null, subjectUid, laneUid, ""))

    fun open(task: TaskView) = edit(TaskEditor(task.uid, task.subjectUid, task.laneUid, task.title))

    private fun edit(new: TaskEditor) {
        quiet()
        editor = new
    }

    fun organizeLanes(subjectUid: String) {
        quiet()
        lanes = LaneOrganizer(subjectUid)
    }

    fun close() {
        quiet()
        editor = null
        lanes = null
    }

    suspend fun save() {
        val written = editor ?: return
        val saved = change {
            written.taskUid?.let { api.editTask(it, written.draft()) } ?: api.createTask(written.draft())
        }
        if (saved) editor = null
    }

    suspend fun delete() {
        val uid = editor?.taskUid ?: return
        if (change { api.deleteTask(uid) }) editor = null
    }

    suspend fun move(taskUid: String, laneUid: String) {
        change { api.moveTask(taskUid, laneUid) }
    }

    suspend fun addLane(subjectUid: String, title: String): Boolean =
        change { api.addLane(subjectUid, title, LaneState.TODO) }

    suspend fun renameLane(laneUid: String, title: String): Boolean = change { api.renameLane(laneUid, title) }

    suspend fun setState(laneUid: String, state: LaneState) {
        change { api.setLaneState(laneUid, state) }
    }

    suspend fun moveLane(laneUid: String, up: Boolean) {
        change { api.moveLane(laneUid, up) }
    }

    /** Where the tasks of [leaving] go: the lane chosen, or the first other one. */
    fun destination(board: List<LaneView>, leaving: String): LaneView? {
        val others = board.filter { it.uid != leaving }
        return others.firstOrNull { it.uid == lanes?.destinationUid } ?: others.firstOrNull()
    }

    suspend fun deleteLane(board: List<LaneView>) {
        val organizer = lanes ?: return
        val leaving = organizer.deleting ?: return
        if (change { api.deleteLane(leaving, destination(board, leaving)?.uid) }) organizer.deleting = null
    }
}
