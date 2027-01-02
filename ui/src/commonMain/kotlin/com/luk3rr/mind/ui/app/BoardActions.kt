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
import com.luk3rr.mind.core.mentions.MentionRef
import com.luk3rr.mind.core.mentions.MentionSyntax
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.TaskPlace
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

/** The prefix of the identifiers of the cards of a board being written. */
class PrefixEditor(val subjectUid: String, current: String) {
    var prefix: String by mutableStateOf(current)
}

/** What the person does on the boards: tasks, lanes and markers, and the dialogs where they are written. */
@Suppress("TooManyFunctions") // a state holder: one small function per thing the person can do
class BoardActions(
    private val api: PlanningApi,
    /** Runs one change of the planning; `true` when it was made. */
    private val change: suspend (suspend () -> Result<PlanView>) -> Boolean,
    /** The current name of what a description mentions, to keep the names written in it up to date. */
    private val names: (MentionRef) -> String?,
    /** Forgets the problem shown, so that a dialog opens clean. */
    private val quiet: () -> Unit,
) {
    var editor: TaskEditor? by mutableStateOf(null)
        private set

    var lanes: LaneOrganizer? by mutableStateOf(null)
        private set

    var markers: MarkerOrganizer? by mutableStateOf(null)
        private set

    var prefix: PrefixEditor? by mutableStateOf(null)
        private set

    /** The card whose history is open, over anything else. */
    var history: String? by mutableStateOf(null)
        private set

    val dialogOpen: Boolean get() = editor != null || lanes != null || prefix != null || history != null

    fun showHistory(taskUid: String) {
        history = taskUid
    }

    fun closeHistory() {
        history = null
    }

    fun editPrefix(subjectUid: String, current: String?) {
        quiet()
        prefix = PrefixEditor(subjectUid, current.orEmpty())
    }

    suspend fun savePrefix() {
        val written = prefix ?: return
        if (change { api.setPrefix(written.subjectUid, written.prefix) }) prefix = null
    }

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

    /** The cards left under the one that was opened from a mention, the last one on top. */
    private val under = mutableListOf<TaskEditor>()

    /** What was being written when the person went to see something mentioned, and the board it was over. */
    private var held: Held? = null

    private class Held(val editor: TaskEditor, val under: List<TaskEditor>, val board: String?)

    /** Closes what is open; a card opened from another one gives the place back to it. */
    fun close() {
        quiet()
        editor = under.removeLastOrNull()
        lanes = null
        markers = null
        prefix = null
    }

    /** Closes everything that is open, as when the person leaves the board; what was set aside stays. */
    fun closeAll() {
        history = null
        under.clear()
        close()
    }

    /** Opens a card over the one being written, which comes back when this one closes. */
    fun openOver(task: TaskView) {
        editor?.let { under += it }
        open(task)
    }

    /** Puts the card being written out of sight, unsaved, while something else is looked at. */
    fun setAside(board: String?) {
        val written = editor ?: return
        held = Held(written, under.toList(), board)
        under.clear()
        editor = null
    }

    /** Brings back the card set aside, once the person is where it was or out of any board. */
    fun resume(board: String?) {
        val waiting = held ?: return
        if (editor != null || (board != null && board != waiting.board)) return
        held = null
        under.clear()
        under += waiting.under
        editor = waiting.editor
    }

    suspend fun save() {
        val written = editor ?: return
        val draft = written.draft()
        val dated = draft.copy(description = MentionSyntax.relabel(draft.description, names))
        val saved = change {
            written.taskUid?.let { api.editTask(it, dated) } ?: api.createTask(dated)
        }
        if (saved) editor = under.removeLastOrNull()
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
        if (change { api.deleteTask(uid) }) editor = under.removeLastOrNull()
    }

    suspend fun move(taskUid: String, laneUid: String) {
        change { api.moveTask(taskUid, laneUid) }
    }

    suspend fun place(taskUid: String, laneUid: String, place: TaskPlace) {
        change { api.placeTask(taskUid, laneUid, place) }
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
