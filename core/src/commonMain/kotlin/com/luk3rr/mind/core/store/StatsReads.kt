/*
 * Filename: StatsReads.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** How often a group of cards or questions was answered, and how many of those answers were good. */
data class Tally(val total: Int, val good: Int)

/** What the statistics by topic are made of, read in one go; a `null` key is the items without a topic. */
data class TopicFigures(
    /** Card reviews of approved cards: the total, and those rated Hard or better. */
    val cards: Map<Int?, Tally>,
    /** Answers to approved questions: the total, and the right ones. */
    val questions: Map<Int?, Tally>,
    val names: Map<Int, String>,
    /** Topics (or `null`) that hold at least one approved item. */
    val withItems: Set<Int?>,
    /** Approved cards and approved questions each topic holds. */
    val sizes: Map<Int?, Pair<Int, Int>>,
)

/** An item that was made from a material, with where it stands. */
data class MaterialItem(val id: Int, val kind: String, val status: String, val materialId: Int)

/** What the statistics by material are made of, read in one go. */
data class MaterialFigures(
    val materials: List<Pair<Int, String>>,
    val items: List<MaterialItem>,
    val cardEvents: Map<Int, Tally>,
    val questionEvents: Map<Int, Tally>,
    /** Cards that are past their first study and due at the moment asked. */
    val dueCards: Set<Int>,
)

/** One line of the review log that matters for retention. */
data class ReviewedCard(val day: String, val rating: Int, val previousStateJson: String)

/** Answers given at one level of confidence: how many, and how many were right. */
data class ConfidenceTally(val level: Int, val answers: Int, val correct: Int)

/** A topic with the number of wrong answers that were given with the highest confidence. */
data class ConfidentWrong(val topicId: Int, val name: String, val count: Int)

/** Reviews and answers counted by study day. */
data class PerDay(val reviews: Map<String, Int>, val attempts: Map<String, Int>)

/** The counts of the summary: today, the totals, and every study day that had activity. */
data class SummaryCounts(
    val reviewedToday: Int,
    val answeredToday: Int,
    val totalReviews: Int,
    val totalAttempts: Int,
    val activeDays: Set<String>,
)

/** What was answered on one study day about one topic (`null` for none): card reviews or questions. */
data class DayAnswers(val day: String, val topic: String?, val questions: Boolean, val total: Int, val good: Int)

/** The reads the statistics are computed from; the calculations themselves are in the core. */
interface StatsReads {
    suspend fun topicFigures(): TopicFigures

    suspend fun materialFigures(dueAt: String): MaterialFigures

    /** Lines of the review log from [firstDay] on that have a previous state (the card had been studied). */
    suspend fun reviewedCards(firstDay: String): List<ReviewedCard>

    /** Answers with a confidence from [firstDay] on, by level of confidence. */
    suspend fun confidenceTallies(firstDay: String): List<ConfidenceTally>

    /** The topics with most wrong answers given with the highest confidence, from [firstDay] on, at most [limit]. */
    suspend fun confidentWrong(firstDay: String, limit: Int): List<ConfidentWrong>

    suspend fun perDay(firstDay: String): PerDay

    suspend fun summaryCounts(today: String): SummaryCounts

    /** When each studied, approved card due until [cutoff] became due, the oldest first. */
    suspend fun dueCardTimes(cutoff: String): List<String>

    /** Card reviews (good when rated Hard or better) and answers to questions from [firstDay] on, by day and topic. */
    suspend fun answersByDay(firstDay: String): List<DayAnswers>
}

/** Reads that find nothing, for stores that do not hold statistics data (tests of other features). */
object EmptyStatsReads : StatsReads {
    override suspend fun topicFigures() = TopicFigures(emptyMap(), emptyMap(), emptyMap(), emptySet(), emptyMap())

    override suspend fun materialFigures(dueAt: String) =
        MaterialFigures(emptyList(), emptyList(), emptyMap(), emptyMap(), emptySet())

    override suspend fun reviewedCards(firstDay: String) = emptyList<ReviewedCard>()

    override suspend fun confidenceTallies(firstDay: String) = emptyList<ConfidenceTally>()

    override suspend fun confidentWrong(firstDay: String, limit: Int) = emptyList<ConfidentWrong>()

    override suspend fun perDay(firstDay: String) = PerDay(emptyMap(), emptyMap())

    override suspend fun summaryCounts(today: String) = SummaryCounts(0, 0, 0, 0, emptySet())

    override suspend fun dueCardTimes(cutoff: String) = emptyList<String>()

    override suspend fun answersByDay(firstDay: String) = emptyList<DayAnswers>()
}
