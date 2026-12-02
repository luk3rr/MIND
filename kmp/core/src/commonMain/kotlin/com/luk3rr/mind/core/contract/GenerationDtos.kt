/*
 * Filename: contract/GenerationDtos.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private const val MAX_QUANTITY_ASKED = 200
private const val MAX_INSTRUCTIONS_TEXT = 2000
private const val MAX_TOPIC_NAME = 200
private val KINDS = setOf("card", "question")
private val SUBTYPES = setOf(
    "qa",
    "cloze",
    "compare",
    "true_false",
    "certo_errado",
    "multiple_choice_4",
    "multiple_choice_5",
    "calculation_4",
    "calculation_5",
)

/** `generation:estimate` and `generation:start` input. */
@Serializable
data class GenerationRequest(
    val workspaceId: Int,
    val subtype: String,
    val quantity: Int,
    val kind: String,
    /** The material to generate from; left out when training on [topicId]. */
    val materialId: Int? = null,
    val topicId: Int? = null,
    val pageFrom: Int? = null,
    val pageTo: Int? = null,
    /** What the person wants on top of the type: a focus, a style, a constraint. */
    val instructions: String? = null,
    /** Write new variations of the items already approved on this material or topic. */
    val variations: Boolean? = null,
    /** Puts every item of the run in this topic (created when new) instead of the labels of the model. */
    val topicName: String? = null,
) {
    init {
        require(listOfNotNull(workspaceId, materialId, topicId, pageFrom, pageTo).all { it >= 1 }) {
            "ids and pages start at 1"
        }
        require(subtype in SUBTYPES) { "unknown subtype" }
        require(kind in KINDS) { "unknown kind" }
        require(quantity in 1..MAX_QUANTITY_ASKED) { "quantity is 1 to $MAX_QUANTITY_ASKED" }
        require((instructions?.length ?: 0) <= MAX_INSTRUCTIONS_TEXT) { "instructions are too long" }
        require((topicName?.length ?: 0) <= MAX_TOPIC_NAME) { "the topic name is too long" }
    }
}

/** `generation:estimate` output. */
@Serializable
data class GenerationEstimate(
    val estimatedUsd: Double?,
    val chunks: Int,
    val batches: Int,
    val promptChars: Int,
    /** The material, once analyzed, has exam questions and no content to teach. */
    val onlyQuestions: Boolean,
)

/** `generation:cancel` and `generation:get` input. */
@Serializable
data class GenerationRunInput(val workspaceId: Int, val runId: Int) {
    init {
        require(workspaceId >= 1 && runId >= 1) { "ids start at 1" }
    }
}

/** `generation:cancel` output. */
@Serializable
data class CancelOutput(val cancelled: Boolean)
