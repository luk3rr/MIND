/*
 * Filename: StudyReads.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** The group of cards a session studies; an absent field means "no restriction". Only approved cards count. */
data class CardFilter(val topicId: Int? = null, val materialId: Int? = null, val subtype: String? = null)

/** A card in a queue, with what a mixed queue needs to rotate over its topics or materials. */
data class QueueRow(val itemId: Int, val topicId: Int?, val materialId: Int?)

/** How many cards wait in each part of the queue. */
data class QueueCounts(val learning: Int, val review: Int, val unseen: Int)

/** What the review log says about one study day. */
data class DayReviews(val reviewed: Int, val newStudied: Int)

/** A choice of a filter and how many approved items it holds; subtypes have no id, only the label. */
data class NamedCount(val id: Int?, val label: String, val count: Int)

/** The options of the filters of a session. */
data class FacetCounts(
    val topics: List<NamedCount>,
    val materials: List<NamedCount>,
    val subtypes: List<NamedCount>,
    val cards: Int,
    val questions: Int,
)

/** The counts of the library the Today screen shows. */
data class LibraryCounts(val materials: Int, val cards: Int, val questions: Int, val pendingFeedback: Int)

/** The reads the queue, the counts and the summary of the day are made of. Results come in the order the queue uses. */
interface StudyReads {
    /** Learning or relearning cards due at [cutoff] or before, the oldest due first. */
    suspend fun dueLearning(cutoff: String, filter: CardFilter, limit: Int): List<QueueRow>

    /** Cards in review due at [cutoff] or before, the oldest due first. */
    suspend fun dueReview(cutoff: String, filter: CardFilter, limit: Int): List<QueueRow>

    /** Approved cards that were never studied, in the order they were approved. */
    suspend fun unseen(filter: CardFilter, limit: Int): List<QueueRow>

    /** How many cards wait: learning due at [learningCutoff], review due at [reviewCutoff], and the unseen ones. */
    suspend fun queueCounts(learningCutoff: String, reviewCutoff: String, filter: CardFilter): QueueCounts

    /** The due times (oldest first) of learning cards that are due after [after] and not after [until]. */
    suspend fun waitingDue(after: String, until: String, filter: CardFilter): List<String>

    /** How many reviews were logged on a study day, and how many of those were the first of a card. */
    suspend fun dayReviews(day: String): DayReviews

    suspend fun facets(): FacetCounts

    /** The counts of the library; [now] decides which feedback is ready. */
    suspend fun libraryCounts(now: String): LibraryCounts
}

/** Reads that find nothing, for stores that do not hold study data (tests of other features). */
object EmptyStudyReads : StudyReads {
    override suspend fun dueLearning(cutoff: String, filter: CardFilter, limit: Int) = emptyList<QueueRow>()

    override suspend fun dueReview(cutoff: String, filter: CardFilter, limit: Int) = emptyList<QueueRow>()

    override suspend fun unseen(filter: CardFilter, limit: Int) = emptyList<QueueRow>()

    override suspend fun queueCounts(learningCutoff: String, reviewCutoff: String, filter: CardFilter) =
        QueueCounts(0, 0, 0)

    override suspend fun waitingDue(after: String, until: String, filter: CardFilter) = emptyList<String>()

    override suspend fun dayReviews(day: String) = DayReviews(0, 0)

    override suspend fun facets() = FacetCounts(emptyList(), emptyList(), emptyList(), 0, 0)

    override suspend fun libraryCounts(now: String) = LibraryCounts(0, 0, 0, 0)
}
