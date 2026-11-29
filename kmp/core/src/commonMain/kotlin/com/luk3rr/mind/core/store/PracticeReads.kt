/*
 * Filename: store/PracticeReads.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** What the attempts of one question say: the last one, whether it was right, and how many there are. */
data class AttemptHistory(val lastId: Long, val lastCorrect: Boolean, val attempts: Int)

/** An item with what the practice shows: the payload, where it came from and where the PDF can be opened. */
data class ItemDetail(
    val id: Int,
    val runId: Int,
    val kind: String,
    val subtype: String,
    val payloadJson: String,
    val status: String,
    val topic: String?,
    val sourceTitle: String,
    val sourcePage: Int?,
    val quote: String,
    val chunkId: Int?,
    /** The material of the cited PDF, when the quote can be checked in it. */
    val pdfMaterialId: Int?,
    val topicId: Int? = null,
    /** The material the item's run belongs to. */
    val runMaterialId: Int? = null,
)

/** One saved answer of a question. */
data class AttemptRow(
    val id: Int,
    val itemId: Int,
    val answer: String,
    val correct: Boolean,
    val confidence: Int?,
    val answeredAt: String,
)

/** An answer about to be saved. */
data class NewAttempt(
    val itemId: Int,
    val answer: String,
    val correct: Boolean,
    val seconds: Double?,
    val answeredAt: String,
    val day: String,
    val confidence: Int?,
    val releaseAt: String?,
    val seenAt: String?,
)

/** How many answers were given on a study day, and how many were right. */
data class DayAttempts(val answered: Int, val correct: Int)

/** The writes of the practice: answers and the release of their feedback. */
interface AttemptWriter {
    /** Saves an answer of a question and returns its id. */
    fun insertAttempt(row: NewAttempt): Long

    /** Makes visible, at [at], the feedback of the given answers that still wait for a release. */
    fun releaseAttempts(ids: List<Int>, at: String)

    /** Marks the feedback of the given answers as seen at [at], unless it was seen before. */
    fun markSeen(ids: List<Int>, at: String)

    /** Marks the feedback of the given answers as seen at [at], whether it was seen before or not. */
    fun markSeenNow(ids: List<Int>, at: String)

    /** Releases, at [at], every answer that waits for the end of a block; returns how many there were. */
    fun releaseAbandoned(at: String): Int
}

/** The reads of the practice: the questions of the queue, what was answered and the feedback that waits. */
interface PracticeReads {
    /** Approved questions in the order they were approved; the filter limits topic, material and subtype. */
    suspend fun practiceQuestions(filter: CardFilter): List<QueueRow>

    /** The attempts of every question that has any, by item id. */
    suspend fun attemptHistory(): Map<Int, AttemptHistory>

    suspend fun attemptsOn(day: String): DayAttempts

    /** The options of the filters for questions. */
    suspend fun questionFacets(): FacetCounts

    /** Any item with the fields the practice needs, or `null`. */
    suspend fun itemDetail(id: Int): ItemDetail?

    /** The attempts with these ids, in no particular order. */
    suspend fun attempts(ids: List<Int>): List<AttemptRow>

    /** Ids of the answers whose feedback is ready at [now] and not seen yet, the oldest answer first. */
    suspend fun pendingAttemptIds(now: String, limit: Int): List<Int>

    suspend fun pendingFeedbackCount(now: String): Int
}

/** Practice reads that find nothing, for stores that hold no questions (tests of other features). */
object EmptyPracticeReads : PracticeReads {
    override suspend fun practiceQuestions(filter: CardFilter) = emptyList<QueueRow>()

    override suspend fun attemptHistory() = emptyMap<Int, AttemptHistory>()

    override suspend fun attemptsOn(day: String) = DayAttempts(0, 0)

    override suspend fun questionFacets() = FacetCounts(emptyList(), emptyList(), emptyList(), 0, 0)

    override suspend fun itemDetail(id: Int): ItemDetail? = null

    override suspend fun attempts(ids: List<Int>) = emptyList<AttemptRow>()

    override suspend fun pendingAttemptIds(now: String, limit: Int) = emptyList<Int>()

    override suspend fun pendingFeedbackCount(now: String) = 0
}
