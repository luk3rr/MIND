/*
 * Filename: CadernoModel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ErrorsList
import com.luk3rr.mind.core.contract.ErrorsListInput
import com.luk3rr.mind.core.contract.PracticeCountsInput
import com.luk3rr.mind.core.contract.Result

private const val ERRORS_PER_PAGE = 10

sealed interface CadernoState {
    data object Loading : CadernoState

    /** There is no mistake to show yet. */
    data object Empty : CadernoState

    data class Failed(val message: String) : CadernoState

    data class Ready(val list: ErrorsList) : CadernoState
}

/** The error notebook: the cards made from missed questions or rated "Errei", by topic. */
class CadernoModel(private val core: CoreApi, private val workspaceId: Int) {
    var state: CadernoState by mutableStateOf(CadernoState.Loading)
        private set

    /** The topic the list is limited to; `null` shows every topic. */
    var topicId: Int? by mutableStateOf(null)
        private set

    /** How many questions answered wrongly wait to be redone. */
    var toRedo: Int by mutableStateOf(0)
        private set

    val position = ListPosition(ERRORS_PER_PAGE)

    suspend fun load() {
        when (val result = core.notebook.list(ErrorsListInput(workspaceId, topicId))) {
            is Result.Fail -> state = CadernoState.Failed(result.error.message)

            is Result.Ok ->
                state =
                    if (result.data.counts.total == 0) CadernoState.Empty else CadernoState.Ready(result.data)
        }
        toRedo = (core.practice.counts(PracticeCountsInput(workspaceId)) as? Result.Ok)?.data?.retry ?: 0
    }

    suspend fun filter(topic: Int?) {
        topicId = topic
        position.reset()
        load()
    }
}
