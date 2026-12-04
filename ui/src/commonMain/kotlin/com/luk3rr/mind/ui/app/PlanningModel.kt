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
import com.luk3rr.mind.core.planning.AdvanceUndo
import com.luk3rr.mind.core.planning.PlanView

sealed interface PlanningState {
    data object Loading : PlanningState

    data class Failed(val message: String) : PlanningState

    data class Ready(val plan: PlanView) : PlanningState
}

/**
 * The study planning. There is one for the whole data folder, above the workspaces, so switching workspace keeps it,
 * with the advance that can still be taken back.
 */
class PlanningModel(private val api: PlanningApi) {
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

    /** True while an action is being saved: the buttons wait, so nothing is done twice. */
    var saving by mutableStateOf(false)
        private set

    val plan: PlanView? get() = (state as? PlanningState.Ready)?.plan

    val canWrite: Boolean get() = plan?.writable == true && !saving

    suspend fun load() {
        state = when (val result = api.load()) {
            is Result.Ok -> PlanningState.Ready(result.data)
            is Result.Fail -> PlanningState.Failed(result.error.message)
        }
    }

    /** Asks again after a failure. */
    suspend fun retry() {
        state = PlanningState.Loading
        load()
    }

    fun organize() {
        problem = null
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
