/*
 * Filename: QueueBuilderTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.clock.UTC
import com.luk3rr.mind.core.contract.MixBy
import com.luk3rr.mind.core.contract.MixRequest
import com.luk3rr.mind.core.store.CardFilter
import com.luk3rr.mind.core.store.DayReviews
import com.luk3rr.mind.core.store.EmptyStudyReads
import com.luk3rr.mind.core.store.QueueCounts
import com.luk3rr.mind.core.store.QueueRow
import com.luk3rr.mind.core.store.StudyReads
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 2026-03-10T15:00:00.000Z. */
private const val NOW = 1_773_154_800_000L

private fun row(id: Int, topic: Int? = null) = QueueRow(id, topic, null)

/** Reads that answer from lists, the way the database does: the oldest first, cut at the limit. */
private class ScriptedReads(
    val learning: List<QueueRow> = emptyList(),
    val review: List<QueueRow> = emptyList(),
    val unseen: List<QueueRow> = emptyList(),
    val waiting: List<String> = emptyList(),
    val day: DayReviews = DayReviews(0, 0),
) : StudyReads by EmptyStudyReads {
    var learningCutoff = ""
    var reviewCutoff = ""

    override suspend fun dueLearning(cutoff: String, filter: CardFilter, limit: Int): List<QueueRow> {
        learningCutoff = cutoff
        return learning.take(limit)
    }

    override suspend fun dueReview(cutoff: String, filter: CardFilter, limit: Int): List<QueueRow> {
        reviewCutoff = cutoff
        return review.take(limit)
    }

    override suspend fun unseen(filter: CardFilter, limit: Int): List<QueueRow> = unseen.take(limit)

    override suspend fun queueCounts(learningCutoff: String, reviewCutoff: String, filter: CardFilter) =
        QueueCounts(learning.size, review.size, unseen.size)

    override suspend fun waitingDue(after: String, until: String, filter: CardFilter) = waiting

    override suspend fun dayReviews(day: String) = day.let { this.day }
}

private fun store(reads: StudyReads, settings: Map<String, String> = emptyMap()) =
    MemoryWorkspace(settings = settings, reads = reads)

class QueueBuilderTest {
    private val builder = QueueBuilder(UTC)

    private suspend fun ids(reads: ScriptedReads, request: QueueRequest, settings: Map<String, String> = emptyMap()) =
        builder.queue(store(reads, settings), request).map { it.itemId }

    @Test
    fun learningCardsComeFirstThenReviewsThenNewCards() = runTest {
        val reads =
            ScriptedReads(learning = listOf(row(1), row(2)), review = listOf(row(3)), unseen = listOf(row(4), row(5)))
        assertEquals(listOf(1, 2, 3, 4, 5), ids(reads, QueueRequest(NOW, limit = 10)))
        assertEquals(listOf(1), ids(reads, QueueRequest(NOW)))
    }

    @Test
    fun newCardsStopAtTheDailyLimitMinusTheOnesAlreadyStudied() = runTest {
        val reads = ScriptedReads(unseen = (10..20).map { row(it) }, day = DayReviews(reviewed = 3, newStudied = 2))
        val settings = mapOf("new_per_day" to "5")
        assertEquals(listOf(10, 11, 12), ids(reads, QueueRequest(NOW, limit = 10), settings))
        assertEquals(listOf(10, 11, 12, 13, 14), ids(reads, QueueRequest(NOW, limit = 10, extraNew = 2), settings))
        val done = ScriptedReads(unseen = listOf(row(1)), day = DayReviews(0, 5))
        assertEquals(emptyList(), ids(done, QueueRequest(NOW, limit = 10), settings))
    }

    @Test
    fun studyingEarlyBringsTheLearningCardsOfTheRestOfTheDay() = runTest {
        val reads = ScriptedReads()
        ids(reads, QueueRequest(NOW))
        assertEquals("2026-03-10T15:00:00.000Z", reads.learningCutoff)
        assertEquals("2026-03-11T04:00:00.000Z", reads.reviewCutoff)
        ids(reads, QueueRequest(NOW, early = true))
        assertEquals("2026-03-11T04:00:00.000Z", reads.learningCutoff)
    }

    @Test
    fun aMixedQueueRotatesOverTheTopicsAndCarriesTheKeyOfEachCard() = runTest {
        val reads = ScriptedReads(review = listOf(row(1, 1), row(2, 1), row(3, 2), row(4, 3)))
        val request = QueueRequest(NOW, limit = 4, mix = MixRequest(MixBy.TOPIC, null))
        val queue = builder.queue(store(reads), request)
        assertEquals(listOf(1, 3, 4, 2), queue.map { it.itemId })
        assertEquals(listOf("t:1", "t:2", "t:3", "t:1"), queue.map { it.mixKey })
        val after = builder.queue(store(reads), QueueRequest(NOW, mix = MixRequest(MixBy.TOPIC, "t:1")))
        assertEquals(3, after.single().itemId)
    }

    @Test
    fun aMixedQueueAlsoRotatesOverTheNewCards() = runTest {
        val reads = ScriptedReads(unseen = listOf(row(7, 2), row(8, 2), row(9, 1)))
        val queue = builder.queue(store(reads), QueueRequest(NOW, limit = 3, mix = MixRequest(MixBy.TOPIC, null)))
        assertEquals(listOf(9, 7, 8), queue.map { it.itemId })
    }

    @Test
    fun theCountsAddUpWhatIsDueAndWhatMayStillBeNew() = runTest {
        val reads =
            ScriptedReads(
                learning = listOf(row(1)),
                review = listOf(row(2), row(3)),
                unseen = (10..39).map { row(it) },
                day = DayReviews(7, 3),
            )
        val counts = builder.counts(store(reads), QueueRequest(NOW))
        assertEquals(1, counts.learning)
        assertEquals(2, counts.review)
        assertEquals(17, counts.newAvailable)
        assertEquals(13, counts.newWaiting)
        assertEquals(7, counts.reviewedToday)
        assertEquals(3, counts.newStudiedToday)
        assertEquals(20, counts.toStudy)
        val used = ScriptedReads(unseen = listOf(row(1)), day = DayReviews(0, 99))
        val over = builder.counts(store(used), QueueRequest(NOW))
        assertEquals(0, over.newAvailable)
        assertEquals(1, over.newWaiting)
    }

    @Test
    fun theCardsThatComeBackLaterTodayAreCountedWithTheFirstTime() = runTest {
        val reads = ScriptedReads(waiting = listOf("2026-03-10T16:00:00.000Z", "2026-03-10T18:00:00.000Z"))
        val waiting = checkNotNull(builder.waiting(store(reads), QueueRequest(NOW)))
        assertEquals(2, waiting.count)
        assertEquals("2026-03-10T16:00:00.000Z", waiting.due)
        assertNull(builder.waiting(store(ScriptedReads()), QueueRequest(NOW)))
    }
}
