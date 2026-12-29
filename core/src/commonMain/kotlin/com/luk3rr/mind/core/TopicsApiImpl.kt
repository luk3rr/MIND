/*
 * Filename: TopicsApiImpl.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicDeleteInput
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.TopicList
import com.luk3rr.mind.core.contract.TopicMergeInput
import com.luk3rr.mind.core.contract.TopicRenameInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.topics.TopicService

/** The topic channels over the open workspaces. */
internal class TopicsApiImpl(private val stores: OpenWorkspaces) : TopicsApi {
    private val topics = TopicService()

    override suspend fun list(input: WorkspaceOnlyInput): Result<TopicList> =
        stores.reading(input.workspaceId) { Result.Ok(topics.list(it)) }

    override suspend fun create(workspaceId: Int, name: String): Result<TopicInfo> =
        stores.writing(workspaceId) { topics.create(it, name) }

    override suspend fun rename(input: TopicRenameInput): Result<TopicInfo> =
        stores.writing(input.workspaceId) { topics.rename(it, input.topicId, input.name) }

    override suspend fun merge(input: TopicMergeInput): Result<TopicInfo> =
        stores.writing(input.workspaceId) { topics.merge(it, input.sourceId, input.targetId) }

    override suspend fun delete(input: TopicDeleteInput): Result<EmptyOutput> =
        stores.writing(input.workspaceId) { topics.delete(it, input.topicId) }
}
