/*
 * Filename: StudyModel.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.store.WRITER_ACTIVE
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.core.study.ReviewOutcome

/** Where the person is in the study flow. */
sealed interface StudyScreen {
    data object Folder : StudyScreen

    data class Workspaces(val list: List<WorkspaceInfo>) : StudyScreen

    data class Items(val workspace: WorkspaceInfo, val list: List<ItemInfo>) : StudyScreen

    data class Card(val workspace: WorkspaceInfo, val view: CardView, val outcome: Pair<Rating, ReviewOutcome>?) :
        StudyScreen
}

/** The state of the study flow: a data folder, its workspaces, their items and one card at a time. */
class StudyModel(private val openCore: (String) -> CoreApi, defaultDataDir: String) {
    var dataDir by mutableStateOf(defaultDataDir)
    var screen: StudyScreen by mutableStateOf(StudyScreen.Folder)
        private set
    var error: String? by mutableStateOf(null)
        private set
    var writerActive by mutableStateOf(false)
        private set
    private var core: CoreApi? = null

    /** Opens the data folder and lists its workspaces. */
    suspend fun openFolder() {
        close()
        error = null
        writerActive = false
        val api = openCore(dataDir)
        core = api
        when (val result = api.listWorkspaces()) {
            is Result.Ok -> screen = StudyScreen.Workspaces(result.data.workspaces)
            is Result.Fail -> fail(result.error.message)
        }
    }

    suspend fun openWorkspace(workspace: WorkspaceInfo) {
        val api = core ?: return
        when (val opened = api.openWorkspace(workspace.id)) {
            is Result.Fail -> fail(opened.error.message)

            is Result.Ok -> {
                writerActive = WRITER_ACTIVE in opened.warnings
                when (val items = api.listItems(workspace.id)) {
                    is Result.Ok -> screen = StudyScreen.Items(workspace, items.data.items)
                    is Result.Fail -> fail(items.error.message)
                }
            }
        }
    }

    suspend fun showCard(workspace: WorkspaceInfo, itemId: Int) {
        val api = core ?: return
        when (val view = api.cardView(workspace.id, itemId)) {
            is Result.Ok -> screen = StudyScreen.Card(workspace, view.data, null)
            is Result.Fail -> fail(view.error.message)
        }
    }

    /** Shows what the rating would do; nothing is saved. */
    suspend fun rate(card: StudyScreen.Card, rating: Rating) {
        val api = core ?: return
        when (val outcome = api.previewReview(card.workspace.id, card.view.itemId, rating)) {
            is Result.Ok -> screen = card.copy(outcome = rating to outcome.data)
            is Result.Fail -> fail(outcome.error.message)
        }
    }

    /** Back to the list the current screen came from. */
    suspend fun back() {
        error = null
        when (val current = screen) {
            is StudyScreen.Card -> openWorkspace(current.workspace)
            is StudyScreen.Items -> openFolder()
            else -> Unit
        }
    }

    fun close() {
        (core as? AutoCloseable)?.close()
        core = null
    }

    private fun fail(message: String) {
        error = message
    }
}
