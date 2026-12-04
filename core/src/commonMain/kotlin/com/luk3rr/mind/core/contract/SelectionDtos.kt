/*
 * Filename: contract/SelectionDtos.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/**
 * `selection:estimate` and `selection:generate` input: a passage marked in the reader and what to write from it.
 * [kind] is `card` or `question`; the model decides [quantity], [subject] and [subtype] when they are absent. The core
 * checks the limits and names the field at fault.
 */
@Serializable
data class SelectionRequest(
    val workspaceId: Int,
    val materialId: Int,
    val page: Int?,
    val text: String,
    val kind: String,
    val quantity: Int? = null,
    val subject: String? = null,
    val subtype: String? = null,
    val instructions: String? = null,
) {
    init {
        require(workspaceId >= 1 && materialId >= 1) { "ids start at 1" }
        require(page == null || page >= 1) { "pages start at 1" }
        require(kind == "card" || kind == "question") { "kind is card or question" }
    }
}

/** `selection:estimate` answer; no cost when the price of the model is not known. */
@Serializable
data class SelectionEstimate(val estimatedUsd: Double?, val chars: Int)

/** An item written from a passage; [quote] is the part that supports it and becomes its source when saved. */
@Serializable
data class SelectionDraft(val draft: ItemDraft, val topic: String?, val quote: String)

/** How many proposals were left out, by reason. */
@Serializable
data class SelectionDiscarded(val noSource: Int, val invalid: Int, val duplicate: Int)

/** `selection:generate` answer. Nothing is stored. */
@Serializable
data class SelectionResult(val drafts: List<SelectionDraft>, val discarded: SelectionDiscarded, val costUsd: Double?)
