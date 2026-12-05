/*
 * Filename: store/ReviewStore.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** A row of `generation_run` with the progress of its job and how many drafts it still has. */
data class RunRow(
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
    val discardLog: String,
    val errorCode: String?,
    val errorDetail: String?,
    val jobId: Int?,
    val createdAt: String,
    val finishedAt: String?,
    val jobProgress: Double?,
    val pending: Int,
)

/** An item with its topic name and whether its chunk belongs to a PDF material. */
data class ReviewRow(
    val id: Int,
    val runId: Int,
    val kind: String,
    val subtype: String,
    val payloadJson: String,
    val status: String,
    val topicId: Int?,
    val topicName: String?,
    val chunkId: Int?,
    val sourceTitle: String,
    val sourcePage: Int?,
    val quote: String,
    val edited: Boolean,
    val origin: String,
    val createdAt: String,
    val approvedAt: String?,
    val pdfMaterialId: Int?,
)

/** The reads of the review. */
interface ReviewReads {
    suspend fun run(id: Int): RunRow?

    /** The newest runs the person can review (not the ones the notebook, reader or import made), newest first. */
    suspend fun reviewableRuns(limit: Int): List<RunRow>

    /** The items of a run by id; [status] and [runId] narrow them, [limit] and [offset] page them. */
    suspend fun reviewItems(runId: Int?, status: String?, limit: Int, offset: Int): List<ReviewRow>

    suspend fun reviewItem(id: Int): ReviewRow?

    suspend fun countItems(runId: Int, status: String): Int

    /** The text of a chunk, or `null` when it no longer exists. */
    suspend fun chunkText(chunkId: Int): String?

    /** The id of the topic with this lower-case name, or `null`. */
    suspend fun topicIdByLowerName(lowerName: String): Int?
}

/** The writes of the review, inside the transaction the store opens. */
interface ReviewWriter {
    /** Sets the status; [approvedAt] is written only when given. */
    fun setItemStatus(id: Int, status: String, approvedAt: String?)

    /** Records on an item that the review approved it, and whether it had been edited by then. */
    fun recordApproval(itemId: Int, edited: Boolean)

    /** Records on an item whether the review discarded it as a draft. */
    fun recordReviewDiscard(itemId: Int, discarded: Boolean)

    /** Changes the topic of an item and, when [payloadJson] is given, its text and the edited mark. */
    fun updateItem(id: Int, payloadJson: String?, topicId: Int?)

    /** Creates a topic and returns its id. */
    fun insertTopic(name: String): Int
}

object EmptyReviewReads : ReviewReads {
    override suspend fun run(id: Int): RunRow? = null

    override suspend fun reviewableRuns(limit: Int) = emptyList<RunRow>()

    override suspend fun reviewItems(runId: Int?, status: String?, limit: Int, offset: Int) = emptyList<ReviewRow>()

    override suspend fun reviewItem(id: Int): ReviewRow? = null

    override suspend fun countItems(runId: Int, status: String) = 0

    override suspend fun chunkText(chunkId: Int): String? = null

    override suspend fun topicIdByLowerName(lowerName: String): Int? = null
}
