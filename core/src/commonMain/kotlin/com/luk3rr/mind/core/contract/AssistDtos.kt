/*
 * Filename: contract/AssistDtos.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private const val MAX_INSTRUCTION = 500
private const val MAX_TOPIC = 200
private const val MAX_QUOTE = 2000

/** What the model is asked to do with an item. */
@Serializable
enum class AssistAction {
    @SerialName("improve")
    IMPROVE,

    @SerialName("fix")
    FIX,

    @SerialName("adjust")
    ADJUST,
}

/** `assist:improve` input; [instruction] is required for the "adjust" action. */
@Serializable
data class AssistInput(
    val workspaceId: Int,
    val action: AssistAction,
    val draft: ItemDraft,
    val instruction: String? = null,
    val topic: String? = null,
    /** The passage the item is based on, when it has a source. */
    val quote: String? = null,
) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(instruction == null || instruction.length <= MAX_INSTRUCTION) { "instruction is too long" }
        require(topic == null || topic.length <= MAX_TOPIC) { "topic is too long" }
        require(quote == null || quote.length <= MAX_QUOTE) { "quote is too long" }
    }
}

/** `assist:improve` answer: the item as the model proposes it, and what the call cost. */
@Serializable
data class AssistProposal(val proposal: ItemDraft, val costUsd: Double?)
