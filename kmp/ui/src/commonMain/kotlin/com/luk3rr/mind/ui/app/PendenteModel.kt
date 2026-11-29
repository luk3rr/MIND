/*
 * Filename: PendenteModel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Feedback
import com.luk3rr.mind.core.contract.OpenFeedbackInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

private const val BATCH = 50

/** The feedback that is ready and not seen yet: how many answers wait, and the ones already opened. */
class PendenteModel(private val core: CoreApi, private val workspaceId: Int) {
    var count by mutableIntStateOf(0)
        private set

    /** What was opened in this visit; opening marks it as seen, so it would not come back. */
    var opened: List<Feedback> by mutableStateOf(emptyList())
        private set
    var remaining by mutableIntStateOf(0)
        private set
    var loaded by mutableStateOf(false)
        private set
    var error: String? by mutableStateOf(null)
        private set

    suspend fun load() {
        when (val result = core.practice.pendingCount(WorkspaceOnlyInput(workspaceId))) {
            is Result.Fail -> error = result.error.message

            is Result.Ok -> {
                count = result.data.count
                error = null
            }
        }
        loaded = true
    }

    /** Opens the feedback that is ready, the oldest answer first. */
    suspend fun open() {
        when (val result = core.practice.openFeedback(OpenFeedbackInput(workspaceId, BATCH))) {
            is Result.Fail -> error = result.error.message

            is Result.Ok -> {
                opened = opened + result.data.entries
                remaining = result.data.remaining
                count = result.data.remaining
                error = null
            }
        }
    }
}
