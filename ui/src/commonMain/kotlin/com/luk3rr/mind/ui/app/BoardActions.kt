/*
 * Filename: BoardActions.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.PlanningApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.ReviewUndo
import com.luk3rr.mind.core.planning.TaskView

/** The lanes of a subject being organized, with where the tasks of a deleted one go. */
class LaneOrganizer(val subjectUid: String) {
    var destinationUid: String? by mutableStateOf(null)

    /** The lane whose deletion waits to be confirmed. */
    var deleting: String? by mutableStateOf(null)
}

/** The markers being organized, from the dialog of a task. */
class MarkerOrganizer {
    /** The marker whose deletion waits to be confirmed. */
    var deleting: String? by mutableStateOf(null)
}

/** What the person does on the boards: tasks, lanes and markers, and the dialogs where they are written. */
@Suppress("TooManyFunctions") // a state holder: one small function per thing the person can do
class BoardActions(
    private val api: PlanningApi,
    /** Runs one change of the planning; `true` when it was made. */
    private val change: suspend (suspend () -> Result<PlanView>) -> Boolean,
    /** Forgets the problem shown, so that a dialog opens clean. */
    private val quiet: () -> Unit,
) {
    var editor: TaskEditor? by mutableStateOf(null)
        private set

    var lanes: LaneOrganizer? by mutableStateOf(null)
        private set

    var markers: MarkerOrganizer? by mutableStateOf(null)
        private set

    /** The last review marked as done, while it can be taken back. */
    var reviewed: ReviewUndo? by mutableStateOf(null)
        private set

    val dialogOpen: Boolean get() = editor != null || lanes != null

    fun newTask(subjectUid: String, laneUid: String) = edit(TaskEditor(null, subjectUid, laneUid))

    fun open(task: TaskView) = edit(TaskEditor(task.uid, task.subjectUid, task.laneUid, task))

    private fun edit(new: TaskEditor) {
        quiet()
        editor = new
    }

    fun organizeLanes(subjectUid: String) {
        quiet()
        lanes = LaneOrganizer(subjectUid)
    }

    fun organizeMarkers() {
        quiet()
        markers = MarkerOrganizer()
    }

    /** Goes back to the task the markers were organized from. */
    fun closeMarkers() {
        quiet()
        markers = null
    }

    fun close() {
        quiet()
        editor = null
        lanes = null
        markers = null
    }

    suspend fun save() {
        val written = editor ?: return
        if (write(written)) editor = null
    }

    private suspend fun write(written: TaskEditor): Boolean = change {
        written.taskUid?.let { api.editTask(it, written.draft()) } ?: api.createTask(written.draft())
    }

    /** Saves the task as written and marks its review as done. */
    suspend fun markReviewed() {
        val written = editor ?: return
        val uid = written.taskUid ?: return
        if (!write(written)) return
        val done = change {
            when (val result = api.markReviewed(uid)) {
                is Result.Fail -> result

                is Result.Ok -> {
                    reviewed = result.data.undo
                    Result.Ok(result.data.plan)
                }
            }
        }
        if (done) editor = null
    }

    suspend fun undoReview() {
        val last = reviewed ?: return
        if (change { api.undoReview(last) }) reviewed = null
    }

    suspend fun addMarker(title: String): Boolean = change { api.addMarker(title) }

    suspend fun renameMarker(markerUid: String, title: String): Boolean = change { api.renameMarker(markerUid, title) }

    suspend fun moveMarker(markerUid: String, up: Boolean) {
        change { api.moveMarker(markerUid, up) }
    }

    suspend fun deleteMarker() {
        val organizer = markers ?: return
        val leaving = organizer.deleting ?: return
        if (change { api.deleteMarker(leaving) }) organizer.deleting = null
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
