/*
 * Filename: TopicsModel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicDeleteInput
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.TopicMergeInput
import com.luk3rr.mind.core.contract.TopicRenameInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

private const val TOPICS_PER_PAGE = 10

/** The topics of the workspace: listing, renaming, merging two into one and deleting. */
class TopicsModel(private val core: CoreApi, private val workspaceId: Int) {
    var topics: List<TopicInfo> by mutableStateOf(emptyList())
        private set
    val position = ListPosition(TOPICS_PER_PAGE)
    var error: String? by mutableStateOf(null)
        private set

    suspend fun load() {
        when (val result = core.topics.list(WorkspaceOnlyInput(workspaceId))) {
            is Result.Fail -> error = result.error.message

            is Result.Ok -> {
                topics = result.data.topics
                error = null
            }
        }
    }

    /** The message that explains why a change was refused, or `null` when it was made. */
    suspend fun rename(topicId: Int, name: String): String? =
        change(core.topics.rename(TopicRenameInput(workspaceId, topicId, name)))

    suspend fun merge(sourceId: Int, targetId: Int): String? =
        change(core.topics.merge(TopicMergeInput(workspaceId, sourceId, targetId)))

    suspend fun delete(topicId: Int): String? = change(core.topics.delete(TopicDeleteInput(workspaceId, topicId)))

    private suspend fun <T> change(result: Result<T>): String? = when (result) {
        is Result.Ok -> null.also { load() }
        is Result.Fail -> result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
    }
}
