/*
 * Filename: contract/ChatDtos.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private const val MAX_QUESTION_TEXT = 5000

/** `chat:ask` input. */
@Serializable
data class ChatAskInput(val workspaceId: Int, val question: String) {
    init {
        require(workspaceId >= 1) { "ids start at 1" }
        require(question.length <= MAX_QUESTION_TEXT) { "the question is too long" }
    }
}

/** A passage of the material an answer rests on, verified against the chunk. */
@Serializable
data class CitationInfo(
    val chunkId: Int,
    val materialId: Int,
    val materialTitle: String,
    val page: Int?,
    val section: String?,
    val quote: String,
)

/** One question of the chat and its answer; `supported` is false when the material does not answer it. */
@Serializable
data class ChatReply(
    val id: Int,
    val question: String,
    val answer: String,
    val supported: Boolean,
    val citations: List<CitationInfo>,
    val costUsd: Double,
    val createdAt: String,
)

/** `chat:history` output, the oldest first. */
@Serializable
data class ChatHistory(val messages: List<ChatReply>)

/** `chat:clear` output. */
@Serializable
data class ChatCleared(val cleared: Int)
