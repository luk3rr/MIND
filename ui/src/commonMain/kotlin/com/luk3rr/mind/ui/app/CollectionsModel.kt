/*
 * Filename: CollectionsModel.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CollectionsApi
import com.luk3rr.mind.core.collections.CollectionsView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo

/** What the list of workspaces is narrowed to: every workspace, those in no collection, or one collection. */
sealed interface CollectionChoice {
    data object Every : CollectionChoice

    data object Unassigned : CollectionChoice

    data class One(val uid: String) : CollectionChoice
}

/**
 * The collections of the open folder as the screen of workspaces shows them: the list, the one chosen to narrow the
 * workspaces, and the changes. Every change answers with the reason it was refused, `null` when it was made.
 */
class CollectionsModel(private val api: () -> CollectionsApi?) {
    var view: CollectionsView by mutableStateOf(CollectionsView())
        private set

    var choice: CollectionChoice by mutableStateOf(CollectionChoice.Every)
        private set

    /** The backup of the collections, a file of its own. */
    val backup = CollectionsBackupActions(api) { view = it }

    /** Reads the collections again; a failure leaves the screen with none and read-only. */
    suspend fun refresh() {
        view = (api()?.load() as? Result.Ok)?.data ?: CollectionsView()
        val chosen = choice
        if (chosen is CollectionChoice.One && view.collection(chosen.uid) == null) choice = CollectionChoice.Every
    }

    fun choose(next: CollectionChoice) {
        choice = next
    }

    /** The workspaces that the chosen collection leaves in the list. */
    fun narrow(all: List<WorkspaceInfo>): List<WorkspaceInfo> = when (val chosen = choice) {
        CollectionChoice.Every -> all

        CollectionChoice.Unassigned -> view.unassigned(all.map { it.id }).toSet().let { ids ->
            all.filter { it.id in ids }
        }

        is CollectionChoice.One -> view.collection(chosen.uid)?.workspaceIds.orEmpty().toSet()
            .let { ids -> all.filter { it.id in ids } }
    }

    suspend fun create(name: String): String? = change { it.create(name) }

    suspend fun rename(uid: String, name: String): String? = change { it.rename(uid, name) }

    suspend fun delete(uid: String): String? = change { it.delete(uid) }

    suspend fun setMembership(workspaceId: Int, uids: Set<String>): String? =
        change { it.setMembership(workspaceId, uids) }

    suspend fun createAndAssign(workspaceId: Int, name: String): String? =
        change { it.createAndAssign(workspaceId, name) }

    private suspend fun change(run: suspend (CollectionsApi) -> Result<CollectionsView>): String? {
        val collections = api() ?: return null
        return when (val result = run(collections)) {
            is Result.Fail -> result.error.fields?.joinToString(" ") { it.message } ?: result.error.message

            is Result.Ok -> {
                view = result.data
                null
            }
        }
    }
}
