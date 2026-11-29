/*
 * Filename: store/NotebookReads.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** How many times a card was rated "Errei", and when the last time was. */
data class FailureTally(val count: Int, val last: String)

/** A card of the error notebook, as stored. */
data class ErrorCardRow(
    val id: Int,
    val payloadJson: String,
    val topic: String?,
    val sourceTitle: String,
    val sourcePage: Int?,
    val quote: String,
    val origin: String,
    val createdAt: String,
    val pdfMaterialId: Int?,
)

/** The card that revisits a missed question, about to be saved. */
data class NewErrorCard(
    val runId: Int,
    val subtype: String,
    val payloadJson: String,
    val topicId: Int?,
    val chunkId: Int?,
    val sourceTitle: String,
    val sourcePage: Int?,
    val quote: String,
    val originItemId: Int,
    val createdAt: String,
)

/** A topic with how many approved cards and questions it holds. */
data class TopicRow(val id: Int, val name: String, val cards: Int, val questions: Int)

/** One answer of a pre-test round. */
data class PretestRow(
    val id: Int,
    val itemId: Int,
    val answer: String,
    val correct: Boolean,
    val confidence: Int?,
    val answeredAt: String,
)

/** One answer of a material's pre-test rounds, in the order they were given. */
data class PretestHistoryRow(val roundId: String, val correct: Boolean, val answeredAt: String)

/** A pre-test answer about to be saved. */
data class NewPretestAttempt(
    val itemId: Int,
    val roundId: String,
    val answer: String,
    val correct: Boolean,
    val confidence: Int?,
    val seconds: Double?,
    val answeredAt: String,
    val day: String,
)

/** The reads of the error notebook. */
interface NotebookReads {
    /** The "Errei" ratings of every card that has any, by item id. */
    suspend fun failures(): Map<Int, FailureTally>

    /** Approved cards made from a missed question or rated "Errei" at least once, in no particular order. */
    suspend fun errorCards(topicId: Int?): List<ErrorCardRow>

    /** The id of the card already made from this question, if any. */
    suspend fun cardFor(questionId: Int): Int?

    /** How many answers of the question were wrong. */
    suspend fun missedCount(questionId: Int): Int

    /** The run that holds the notebook cards of a material (or of none), if it exists. */
    suspend fun notebookRun(materialId: Int?): Int?
}

/** The reads of the topics. */
interface TopicReads {
    /** Every topic, by name, with the approved cards and questions it holds. */
    suspend fun topicList(): List<TopicRow>

    /** Whether another topic (not [exceptId]) already has this name in lower case. */
    suspend fun topicNameTaken(lowerName: String, exceptId: Int): Boolean
}

/** The writes of the topics. */
interface TopicWriter {
    fun renameTopic(id: Int, name: String)

    /** Moves every item of [sourceId] to [targetId] and removes the source topic, in the same transaction. */
    fun mergeTopics(sourceId: Int, targetId: Int)

    /** Removes the topic; the database leaves its items without a topic. */
    fun deleteTopic(id: Int)
}

/** The reads of the pre-test. */
interface PretestReads {
    /** Approved questions of the material never answered in practice, in the order they were approved. */
    suspend fun eligibleQuestions(materialId: Int): List<Int>

    /** The questions that appeared in any round. */
    suspend fun askedQuestions(): Set<Int>

    /** The answers of one round, in order. */
    suspend fun pretestRound(roundId: String): List<PretestRow>

    /** The answers of the rounds of a material, in the order they were given. */
    suspend fun pretestHistory(materialId: Int): List<PretestHistoryRow>
}

/** The writes of the pre-test. */
interface PretestWriter {
    fun insertPretestAttempt(row: NewPretestAttempt)
}

/** The writes of the error notebook. */
interface NotebookWriter {
    /** Creates the run that holds the notebook cards of a material (or of none) and returns its id. */
    fun insertNotebookRun(materialId: Int?, at: String): Int

    /** Saves a card made from a missed question and returns its id. */
    fun insertErrorCard(card: NewErrorCard): Int
}

/** Reads that find nothing, for stores that hold no notebook, topics or pre-test (tests of other features). */
object EmptyNotebookReads : NotebookReads, TopicReads, PretestReads {
    override suspend fun failures() = emptyMap<Int, FailureTally>()

    override suspend fun errorCards(topicId: Int?) = emptyList<ErrorCardRow>()

    override suspend fun cardFor(questionId: Int): Int? = null

    override suspend fun missedCount(questionId: Int) = 0

    override suspend fun notebookRun(materialId: Int?): Int? = null

    override suspend fun topicList() = emptyList<TopicRow>()

    override suspend fun topicNameTaken(lowerName: String, exceptId: Int) = false

    override suspend fun eligibleQuestions(materialId: Int) = emptyList<Int>()

    override suspend fun askedQuestions() = emptySet<Int>()

    override suspend fun pretestRound(roundId: String) = emptyList<PretestRow>()

    override suspend fun pretestHistory(materialId: Int) = emptyList<PretestHistoryRow>()
}
