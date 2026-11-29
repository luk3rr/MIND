/*
 * Filename: ManageDtos.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.JsonElement

private const val MAX_TOPIC_NAME = 200
private const val MAX_WORKSPACE_NAME = 500

private fun positive(value: Int, name: String) = require(value >= 1) { "$name starts at 1" }

/** A topic with how many approved cards and questions it holds. */
@Serializable
data class TopicInfo(val id: Int, val name: String, val cards: Int, val questions: Int)

@Serializable
data class TopicList(val topics: List<TopicInfo>)

/** `topics:rename` input. */
@Serializable
data class TopicRenameInput(val workspaceId: Int, val topicId: Int, val name: String) {
    init {
        positive(workspaceId, "workspaceId")
        positive(topicId, "topicId")
        require(name.length <= MAX_TOPIC_NAME) { "name is at most 200 characters" }
    }
}

/** `topics:merge` input: the items of the source move to the target. */
@Serializable
data class TopicMergeInput(val workspaceId: Int, val sourceId: Int, val targetId: Int) {
    init {
        positive(workspaceId, "workspaceId")
        positive(sourceId, "sourceId")
        positive(targetId, "targetId")
    }
}

/** `topics:delete` input. */
@Serializable
data class TopicDeleteInput(val workspaceId: Int, val topicId: Int) {
    init {
        positive(workspaceId, "workspaceId")
        positive(topicId, "topicId")
    }
}

/** `errors:list` input. */
@Serializable
data class ErrorsListInput(val workspaceId: Int, val topicId: Int? = null) {
    init {
        positive(workspaceId, "workspaceId")
        require(topicId == null || topicId >= 1) { "topicId starts at 1" }
    }
}

/** A card of the notebook: made from a missed question or rated "Errei" at least once. */
@Serializable
data class ErrorEntry(
    val itemId: Int,
    val front: String,
    val imageCount: Int? = null,
    val topic: String?,
    val sourceTitle: String,
    val sourcePage: Int?,
    val fromQuestion: Boolean,
    val pdfSource: JsonElement? = null,
    val failures: Int,
    val lastErrorAt: String,
)

@Serializable
data class ErrorCounts(val total: Int, val fromQuestions: Int, val failedCards: Int)

@Serializable
data class ErrorsList(val entries: List<ErrorEntry>, val counts: ErrorCounts, val topics: List<TopicInfo>)

/** `errors:makeCard` input. */
@Serializable
data class MakeCardInput(val workspaceId: Int, val questionId: Int) {
    init {
        positive(workspaceId, "workspaceId")
        positive(questionId, "questionId")
    }
}

@Serializable
data class CardCreated(val itemId: Int, val created: Boolean)

/** `workspace:create` input. */
@Serializable
data class WorkspaceCreateInput(val name: String) {
    init {
        require(name.length <= MAX_WORKSPACE_NAME) { "name is at most 500 characters" }
    }
}

/** `workspace:rename` input. */
@Serializable
data class WorkspaceRenameInput(val id: Int, val name: String) {
    init {
        positive(id, "id")
        require(name.length <= MAX_WORKSPACE_NAME) { "name is at most 500 characters" }
    }
}

/** `workspace:delete` input. */
@Serializable
data class WorkspaceDeleteInput(val id: Int) {
    init {
        positive(id, "id")
    }
}
