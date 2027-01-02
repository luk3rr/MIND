/*
 * Filename: PlanningModel.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.PlanningApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.mentions.MentionsApi
import com.luk3rr.mind.core.planning.AdvanceUndo
import com.luk3rr.mind.core.planning.CardHistory
import com.luk3rr.mind.core.planning.PlanFilter
import com.luk3rr.mind.core.planning.PlanSort
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView

sealed interface PlanningState {
    data object Loading : PlanningState

    data class Failed(val message: String) : PlanningState

    data class Ready(val plan: PlanView) : PlanningState
}

private const val SORT_KEY = "plan.sort"

/**
 * The study planning. There is one for the whole data folder, above the workspaces, so switching workspace keeps it,
 * with the advance that can still be taken back.
 */
@Suppress("TooManyFunctions") // a state holder: one small function per thing the person can do
class PlanningModel(
    private val api: PlanningApi,
    mentionsApi: MentionsApi = object : MentionsApi {},
    /** Where what the person folded and the order of the cards are kept. */
    private val memory: SessionMemory? = null,
    /** The workspaces a subject can be linked to. */
    val workspaces: suspend () -> List<WorkspaceInfo> = { emptyList() },
) {
    var state: PlanningState by mutableStateOf(PlanningState.Loading)
        private set

    /** The last advance, while it can be taken back. */
    var undo: AdvanceUndo? by mutableStateOf(null)
        private set

    /** Why the last action was refused; cleared by the next one that works. */
    var problem: String? by mutableStateOf(null)
        private set

    var organizing by mutableStateOf(false)
        private set

    /** The queue was opened to add a subject: its field starts with the cursor. */
    var addingSubject by mutableStateOf(false)
        private set

    /** True while an action is being saved: the buttons wait, so nothing is done twice. */
    var saving by mutableStateOf(false)
        private set

    val plan: PlanView? get() = (state as? PlanningState.Ready)?.plan

    /** The backup of the planning: a file of its own. */
    val backup = PlanBackupActions(api, ::replaced, ::load)

    val canWrite: Boolean get() = plan?.writable == true && !saving && !backup.busy

    /** What the person does with lanes and tasks. */
    val boards = BoardActions(api, ::change, { mentions.index?.name(it) }) { problem = null }

    /** What the descriptions of the cards can mention. */
    val mentions = MentionsModel(mentionsApi)

    /** What the person chose to see of the tasks, in the cycle and in the list of all of them. */
    var filter by mutableStateOf(PlanFilter())

    /** What was typed to find a subject or a task; it stays between the screens of the planning, like the filters. */
    var search by mutableStateOf("")

    /** The order the cards are shown in, in every screen of the planning; this device keeps it. */
    var sort by mutableStateOf(memory.chosen(SORT_KEY, PlanSort.MANUAL))
        private set

    fun sortBy(next: PlanSort) {
        sort = next
        memory?.savePreference(SORT_KEY, next.name)
    }

    /** Whether a narrow screen shows the filters under the search. */
    var filtersOpen by mutableStateOf(false)

    val folds = PlanFolds(memory)

    /** The subject whose board is open over the cycle. */
    var board: String? by mutableStateOf(null)
        private set

    /** The subject whose deletion waits to be confirmed. */
    var deleting: SubjectView? by mutableStateOf(null)
        private set

    private var folded: Boolean? by mutableStateOf(null)

    /** Whether the band is one line; what the person chose here wins, even where it cannot be saved. */
    val bandFolded: Boolean get() = folded ?: (plan?.bandCollapsed == true)

    fun openBoard(subjectUid: String) {
        problem = null
        board = subjectUid
    }

    fun closeBoard() {
        boards.closeAll()
        board = null
    }

    fun askToDelete(subject: SubjectView) {
        problem = null
        deleting = subject
    }

    fun keep() {
        deleting = null
    }

    suspend fun delete() {
        val subject = deleting ?: return
        if (act({ api.deleteSubject(subject.uid) }) { show(it) }) {
            forget(subject.uid)
            deleting = null
        }
    }

    suspend fun rename(subjectUid: String, title: String): Boolean = change { api.renameSubject(subjectUid, title) }

    suspend fun move(subjectUid: String, up: Boolean) {
        change { api.moveSubject(subjectUid, up) }
    }

    suspend fun complete(subjectUid: String): Boolean =
        change { api.completeSubject(subjectUid) }.also { if (it) forget(subjectUid) }

    suspend fun giveBack(subjectUid: String) {
        change { api.returnSubject(subjectUid) }
    }

    /** Makes a subject the current one; the advance made before can no longer be taken back. */
    suspend fun studyNow(subjectUid: String) {
        if (change { api.makeCurrent(subjectUid) }) undo = null
    }

    suspend fun link(subjectUid: String, workspaceId: Int?) {
        change { api.linkWorkspace(subjectUid, workspaceId) }
    }

    suspend fun fold(collapsed: Boolean) {
        folded = collapsed
        if (plan?.writable == true) change { api.foldBand(collapsed) }
    }

    private suspend fun change(action: suspend () -> Result<PlanView>): Boolean = act(action) { show(it) }

    /** A subject that left the queue takes with it the advance that would bring it back. */
    private fun forget(subjectUid: String) {
        if (undo?.subjectUid == subjectUid) undo = null
        if (board == subjectUid) board = null
    }

    suspend fun load() {
        state = when (val result = api.load()) {
            is Result.Ok -> PlanningState.Ready(result.data)
            is Result.Fail -> PlanningState.Failed(result.error.message)
        }
    }

    /** The history of a card; `null` when there is no such card. */
    suspend fun history(taskUid: String): Result<CardHistory?> = when (val result = api.cardHistories()) {
        is Result.Ok -> Result.Ok(result.data.firstOrNull { it.uid == taskUid })
        is Result.Fail -> result
    }

    /** Asks again after a failure. */
    suspend fun retry() {
        state = PlanningState.Loading
        load()
    }

    fun organize(newSubject: Boolean = false) {
        problem = null
        addingSubject = newSubject
        organizing = true
    }

    fun closeOrganizer() {
        problem = null
        organizing = false
    }

    /** Adds a subject; `false` when it was refused. */
    suspend fun create(title: String): Boolean = act({ api.createSubject(title) }) { show(it) }

    suspend fun advance() {
        act({ api.advance() }) {
            show(it.plan)
            undo = it.undo
        }
    }

    suspend fun undoAdvance() {
        val last = undo ?: return
        act({ api.undoAdvance(last) }) {
            show(it)
            undo = null
        }
    }

    /** Shows another planning: the advance, the board, the dialogs and the filters of the one before go with it. */
    private fun replaced(plan: PlanView) {
        undo = null
        problem = null
        deleting = null
        organizing = false
        filter = PlanFilter()
        search = ""
        closeBoard()
        show(plan)
    }

    private fun show(plan: PlanView) {
        state = PlanningState.Ready(plan)
    }

    private suspend fun <T> act(action: suspend () -> Result<T>, done: (T) -> Unit): Boolean {
        if (saving) return false
        saving = true
        return try {
            when (val result = action()) {
                is Result.Ok -> {
                    problem = null
                    done(result.data)
                    true
                }

                is Result.Fail -> {
                    problem = result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
                    false
                }
            }
        } finally {
            saving = false
        }
    }
}
