/*
 * Filename: store/GenerationStore.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** A chunk that items can be generated from, with what the analysis said about it. */
data class SourceChunkRow(
    val id: Int,
    val materialId: Int,
    val materialTitle: String,
    val page: Int?,
    val section: String?,
    val text: String,
    val role: String?,
    val unit: Int?,
)

/** A topic by id and name. */
data class TopicName(val id: Int, val name: String)

/** How many times the person failed items made from a chunk. */
data class FailedChunk(val chunkId: Int, val failures: Int)

/** A generation run as it is created, waiting for its job. */
data class NewRun(
    val kind: String,
    val subtype: String,
    val materialId: Int?,
    val pageFrom: Int?,
    val pageTo: Int?,
    val topicId: Int?,
    val model: String,
    val requested: Int,
    val createdAt: String,
)

/** What a run has accepted and thrown away so far; [discardLog] is the stored JSON. */
data class RunCounts(
    val generated: Int,
    val discardedNoSource: Int,
    val discardedInvalid: Int,
    val discardedDuplicate: Int,
    val discardedUnsupported: Int,
    val discardedOutOfScope: Int,
    val costUsd: Double,
    val discardLog: String,
)

/** A generated item, waiting for review. */
data class NewDraft(
    val runId: Int,
    val kind: String,
    val subtype: String,
    val payloadJson: String,
    val topicId: Int?,
    val chunkId: Int,
    val sourceTitle: String,
    val sourcePage: Int?,
    val quote: String,
    val createdAt: String,
)

/** The reads of the generation of items; the defaults are for stores that do not hold them. */
interface GenerationReads {
    /** The chunks of a material in order, within the pages when they are given. */
    suspend fun sourceChunks(materialId: Int, pageFrom: Int?, pageTo: Int?): List<SourceChunkRow> = emptyList()

    /** The chunks with these ids, in id order, without what the analysis said. */
    suspend fun sourceChunksById(ids: List<Int>): List<SourceChunkRow> = emptyList()

    suspend fun allTopicNames(): List<TopicName> = emptyList()

    /** The names of the most used topics, the ones with more items first. */
    suspend fun topTopicNames(limit: Int): List<String> = emptyList()

    /** The payloads of the items of a kind (and subtype, when given) that were not discarded. */
    suspend fun itemPayloads(kind: String, subtype: String?): List<String> = emptyList()

    /** The payloads of the approved items of a material (or of a topic, when given), newest first. */
    suspend fun approvedPayloads(kind: String, materialId: Int?, topicId: Int?, limit: Int): List<String> = emptyList()

    /** The failures per source chunk of the approved items of a topic: cards first, then questions. */
    suspend fun failedChunks(topicId: Int): List<FailedChunk> = emptyList()

    /** The source chunks of the items of a topic that were not discarded, by id. */
    suspend fun topicChunkIds(topicId: Int): List<Int> = emptyList()

    /** The payloads of the items of a topic that were not discarded, newest first. */
    suspend fun topicPayloads(topicId: Int, limit: Int): List<String> = emptyList()
}

/** The writes of the generation of items, inside the transaction the store opens. */
interface GenerationWriter {
    /** Creates a run in the state `queued` and returns its id. */
    fun insertRun(run: NewRun): Int = error("not supported")

    fun setRunJob(runId: Int, jobId: Int): Unit = error("not supported")

    fun setRunStatus(runId: Int, status: String): Unit = error("not supported")

    /** Marks that the run used the roles and units of the analysis. */
    fun setRunAnalyzed(runId: Int): Unit = error("not supported")

    fun setRunRounds(runId: Int, rounds: Int): Unit = error("not supported")

    fun finishRun(runId: Int, status: String, errorCode: String?, errorDetail: String?, at: String): Unit =
        error("not supported")

    fun saveRunCounts(runId: Int, counts: RunCounts): Unit = error("not supported")

    fun insertDraft(draft: NewDraft): Int = error("not supported")
}
