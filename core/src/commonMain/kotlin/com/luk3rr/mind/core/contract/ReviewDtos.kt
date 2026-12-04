/*
 * Filename: contract/ReviewDtos.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import com.luk3rr.mind.core.images.validImages
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private const val MAX_IDS = 1000
private const val MAX_BULK_IDS = 5000
private const val MAX_TEXT = 5000
private const val MAX_TOPIC = 200
private const val MAX_OPTIONS = 10
private const val MAX_OPTION_TEXT = 2000
private const val MAX_KEY = 2

private fun positive(value: Int, name: String) = require(value >= 1) { "$name starts at 1" }

private fun positives(ids: List<Int>, max: Int) {
    require(ids.size in 1..max) { "ids are 1 to $max" }
    require(ids.all { it >= 1 }) { "ids start at 1" }
}

/** Why a generated item was left out of a run. */
@Serializable
data class DiscardNote(val reason: String, val front: String)

/** A generation run as the review shows it, with the drafts still waiting. */
@Serializable
data class RunView(
    val id: Int,
    val kind: String,
    val subtype: String,
    val materialId: Int?,
    val pageFrom: Int?,
    val pageTo: Int?,
    val topicId: Int?,
    val model: String,
    val requested: Int,
    val generated: Int,
    val discardedNoSource: Int,
    val discardedInvalid: Int,
    val discardedDuplicate: Int,
    val discardedUnsupported: Int,
    val discardedOutOfScope: Int,
    val rounds: Int,
    val withAnalysis: Boolean,
    val approved: Int,
    val approvedUnedited: Int,
    val discardedReview: Int,
    val costUsd: Double,
    val status: String,
    val discardLog: List<DiscardNote>,
    val errorCode: String?,
    val errorDetail: String?,
    val jobId: Int?,
    val createdAt: String,
    val finishedAt: String?,
    val progress: Double?,
    val pending: Int,
)

/** Where a quote can be checked in the original PDF. */
@Serializable
data class PdfSource(val materialId: Int, val page: Int, val quote: String)

/** An item of a generation as the review shows it; [images] is the object the item stores, empty when it has none. */
@Serializable
data class ReviewItem(
    val id: Int,
    val runId: Int,
    val kind: String,
    val subtype: String,
    val front: String,
    val back: String,
    val status: String,
    val topic: String?,
    val sourceTitle: String,
    val sourcePage: Int?,
    val quote: String,
    val chunkId: Int?,
    val pdfSource: PdfSource?,
    val edited: Boolean,
    val origin: String,
    val createdAt: String,
    val approvedAt: String?,
    val options: List<FeedbackOption>,
    val answer: String?,
    val images: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class ReviewCounts(val draft: Int, val approved: Int, val discarded: Int)

/** `review:list` answer. */
@Serializable
data class ReviewList(val run: RunView, val items: List<ReviewItem>, val counts: ReviewCounts)

/** `review:get` answer: the item and the text of the chunk it came from. */
@Serializable
data class ReviewDetail(val item: ReviewItem, val sourceText: String?)

@Serializable
enum class ItemStatus {
    @SerialName("draft")
    DRAFT,

    @SerialName("approved")
    APPROVED,

    @SerialName("discarded")
    DISCARDED,
}

/** `generation:list` output: the generations that can be reviewed, newest first. */
@Serializable
data class RunList(val runs: List<RunView>)

/** `review:list` input. */
@Serializable
data class ReviewListInput(val workspaceId: Int, val runId: Int, val status: ItemStatus? = null) {
    init {
        positive(workspaceId, "workspaceId")
        positive(runId, "runId")
    }
}

/** `review:get`, `review:discardApproved` and `review:restore` input. */
@Serializable
data class ReviewItemInput(val workspaceId: Int, val itemId: Int) {
    init {
        positive(workspaceId, "workspaceId")
        positive(itemId, "itemId")
    }
}

/** `review:approve` and `review:discard` input. */
@Serializable
data class ReviewIdsInput(val workspaceId: Int, val ids: List<Int>) {
    init {
        positive(workspaceId, "workspaceId")
        positives(ids, MAX_IDS)
    }
}

/** `review:approveAll` input. */
@Serializable
data class ReviewRunInput(val workspaceId: Int, val runId: Int) {
    init {
        positive(workspaceId, "workspaceId")
        positive(runId, "runId")
    }
}

/** What approving or discarding did: how many changed and how many did not apply. */
@Serializable
data class ReviewResult(val approved: Int, val discarded: Int, val skipped: Int)

/**
 * `review:edit` input. [images] are the pictures of the whole item and are sent only when they changed; `null` keeps
 * the current ones.
 */
@Serializable
data class ReviewEditInput(
    val workspaceId: Int,
    val itemId: Int,
    val front: String,
    val back: String,
    val topic: String?,
    val options: List<FeedbackOption>? = null,
    val answer: String? = null,
    val images: JsonElement? = null,
) {
    init {
        positive(workspaceId, "workspaceId")
        positive(itemId, "itemId")
        require(front.length <= MAX_TEXT && back.length <= MAX_TEXT) { "text is at most $MAX_TEXT characters" }
        require(topic == null || topic.length <= MAX_TOPIC) { "topic is at most $MAX_TOPIC characters" }
        require(options == null || options.size <= MAX_OPTIONS) { "at most $MAX_OPTIONS options" }
        require(
            options.orEmpty().all {
                it.key.length <= MAX_KEY && it.text.length <= MAX_OPTION_TEXT
            },
        ) { "option too long" }
        require(options.orEmpty().all { it.why.length <= MAX_OPTION_TEXT }) { "why is too long" }
        require(answer == null || answer.length <= MAX_KEY) { "answer is at most $MAX_KEY characters" }
        require(validImages(images)) { "images are not valid" }
    }
}

/** `review:discardApproved` answer. */
@Serializable
data class DiscardedFlag(val discarded: Boolean)

/** `review:restore` answer: the status the item came back with, or `null` when it was not discarded. */
@Serializable
data class RestoredStatus(val status: ItemStatus?)

@Serializable
enum class BulkAction {
    @SerialName("topic")
    TOPIC,

    @SerialName("discard")
    DISCARD,

    @SerialName("restore")
    RESTORE,

    @SerialName("approve")
    APPROVE,
}

/** `items:bulk` input; [topic] is used by the `topic` action (`null` or empty removes the topic). */
@Serializable
data class BulkInput(val workspaceId: Int, val ids: List<Int>, val action: BulkAction, val topic: String? = null) {
    init {
        positive(workspaceId, "workspaceId")
        positives(ids, MAX_BULK_IDS)
        require(topic == null || topic.length <= MAX_TOPIC) { "topic is at most $MAX_TOPIC characters" }
    }
}

@Serializable
data class BulkResult(val changed: Int, val skipped: Int)
