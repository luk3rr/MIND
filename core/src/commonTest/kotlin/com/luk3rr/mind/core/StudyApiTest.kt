/*
 * Filename: StudyApiTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.MixBy
import com.luk3rr.mind.core.contract.MixRequest
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyFilter
import com.luk3rr.mind.core.contract.StudyNextInput
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudySaveSettingsInput
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.store.CardFilter
import com.luk3rr.mind.core.store.DayReviews
import com.luk3rr.mind.core.store.EmptyStudyReads
import com.luk3rr.mind.core.store.FacetCounts
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.LibraryCounts
import com.luk3rr.mind.core.store.NamedCount
import com.luk3rr.mind.core.store.QueueCounts
import com.luk3rr.mind.core.store.QueueRow
import com.luk3rr.mind.core.store.StudyReads
import com.luk3rr.mind.core.study.MemoryWorkspace
import com.luk3rr.mind.core.study.cardItem
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A queue made of a few cards, one of them waiting for later today. */
private class TwoCards(private val waiting: List<String> = emptyList()) : StudyReads by EmptyStudyReads {
    override suspend fun dueReview(cutoff: String, filter: CardFilter, limit: Int) =
        listOf(QueueRow(2, 5, null), QueueRow(1, 6, null)).take(limit)

    override suspend fun queueCounts(learningCutoff: String, reviewCutoff: String, filter: CardFilter) =
        QueueCounts(0, 2, 0)

    override suspend fun waitingDue(after: String, until: String, filter: CardFilter) = waiting

    override suspend fun dayReviews(day: String) = DayReviews(4, 1)

    override suspend fun facets() = FacetCounts(
        topics = listOf(NamedCount(1, "Biology", 3)),
        materials = listOf(NamedCount(2, "Notes", 3)),
        subtypes = listOf(NamedCount(null, "qa", 3)),
        cards = 3,
        questions = 1,
    )

    override suspend fun libraryCounts(now: String) = LibraryCounts(2, 3, 1, 4)
}

private suspend fun open(workspace: MemoryWorkspace) = openCore(workspace)

private fun cards(reads: StudyReads = TwoCards()) =
    MemoryWorkspace(items = listOf(cardItem(1), cardItem(2)), reads = reads)

class StudyApiTest {
    @Test
    fun todayAnswersTheCountsTheSettingsTheDefaultsAndTheFacets() = runTest {
        val today = open(cards()).study.today(StudyTodayInput(1, StudyFilter(topicId = 5))).data()
        assertEquals(2, today.counts.review)
        assertEquals(4, today.counts.reviewedToday)
        assertEquals(20, today.settings.newPerDay)
        assertEquals(today.settings, today.defaults)
        assertEquals(listOf("Biology"), today.facets.topics.map { it.label })
        assertEquals("qa", today.facets.subtypes.single().label)
        assertEquals(3, today.facets.cards)
    }

    @Test
    fun nextAnswersTheFirstCardOfTheQueueWithItsPreviews() = runTest {
        val next = open(cards()).study.next(StudyNextInput(1)).data()
        assertEquals(2, checkNotNull(next.card).itemId)
        assertEquals(true, next.card.isNew)
        assertNull(next.waiting)
        assertNull(next.mixKey)
    }

    @Test
    fun aMixedQueueTellsTheGroupOfTheCardSoTheScreenCanContinue() = runTest {
        val input = StudyNextInput(1, mix = MixRequest(MixBy.TOPIC, "t:5"))
        val next = open(cards()).study.next(input).data()
        assertEquals(1, checkNotNull(next.card).itemId)
        assertEquals("t:6", next.mixKey)
    }

    @Test
    fun aGivenCardIsShownInsteadOfTheQueue() = runTest {
        val next = open(cards()).study.next(StudyNextInput(1, itemId = 1)).data()
        assertEquals(1, checkNotNull(next.card).itemId)
        val missing = assertIs<Result.Fail>(open(cards()).study.next(StudyNextInput(1, itemId = 99)))
        assertEquals(ErrorCode.ITEM_NOT_FOUND, missing.error.code)
    }

    @Test
    fun withNothingLeftNextSaysWhenTheNextOneComesBack() = runTest {
        val empty = object : StudyReads by EmptyStudyReads {
            override suspend fun waitingDue(after: String, until: String, filter: CardFilter) =
                listOf("2026-03-10T16:00:00.000Z")
        }
        val next = open(cards(empty)).study.next(StudyNextInput(1)).data()
        assertNull(next.card)
        assertEquals(1, checkNotNull(next.waiting).count)
    }

    @Test
    fun theSummaryCountsTheLibrary() = runTest {
        val summary = open(cards()).study.summary(WorkspaceOnlyInput(1)).data()
        assertEquals(2, summary.materials)
        assertEquals(3, summary.cards)
        assertEquals(1, summary.questions)
        assertEquals(4, summary.pendingFeedback)
    }

    @Test
    fun ratingUndoingAndSavingSettingsGoThroughTheSameApi() = runTest {
        val core = open(cards())
        assertIs<Result.Ok<*>>(core.study.rate(StudyRateInput(1, 1, 3)))
        assertEquals(1, core.study.undo(WorkspaceOnlyInput(1)).data().itemId)
        val saved = core.study.saveSettings(StudySaveSettingsInput(1, newPerDay = 3)).data()
        assertEquals(3, saved.newPerDay)
    }

    @Test
    fun aWorkspaceThatIsNotOpenIsNotFound() = runTest {
        val core = DefaultCoreApi(Memory(cards()), "/data", KnownMigrations(emptyList(), emptyList())) { TEST_NOW }
        val results =
            listOf(
                core.study.today(StudyTodayInput(1)),
                core.study.next(StudyNextInput(1)),
                core.study.summary(WorkspaceOnlyInput(1)),
            )
        for (result in results) {
            assertEquals(ErrorCode.WORKSPACE_NOT_FOUND, assertIs<Result.Fail>(result).error.code)
        }
        assertTrue(core.study.rate(StudyRateInput(1, 1, 3)) is Result.Fail)
    }

    @Test
    fun theFacetsOfTheQueueAreInTheNaturalOrderOfTheirNames() = runTest {
        val names = listOf("10. Dez", "1. Um", "2. Dois").mapIndexed { at, name -> NamedCount(at + 1, name, 1) }
        val reads = object : StudyReads by TwoCards() {
            override suspend fun facets() = FacetCounts(names, names, emptyList(), 0, 0)
        }
        val facets = open(cards(reads)).study.today(StudyTodayInput(1)).data().facets
        assertEquals(listOf("1. Um", "2. Dois", "10. Dez"), facets.topics.map { it.label })
        assertEquals(listOf("1. Um", "2. Dois", "10. Dez"), facets.materials.map { it.label })
    }
}
