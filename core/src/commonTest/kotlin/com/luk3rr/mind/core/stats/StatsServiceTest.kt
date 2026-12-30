/*
 * Filename: StatsServiceTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.stats

import com.luk3rr.mind.core.StatsApi
import com.luk3rr.mind.core.contract.CalibrationFlag
import com.luk3rr.mind.core.contract.MaterialFocus
import com.luk3rr.mind.core.contract.StatsCalibrationInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.data
import com.luk3rr.mind.core.openCore
import com.luk3rr.mind.core.store.ConfidenceTally
import com.luk3rr.mind.core.store.ConfidentWrong
import com.luk3rr.mind.core.store.EmptyStatsReads
import com.luk3rr.mind.core.store.MaterialFigures
import com.luk3rr.mind.core.store.MaterialItem
import com.luk3rr.mind.core.store.PerDay
import com.luk3rr.mind.core.store.ReviewedCard
import com.luk3rr.mind.core.store.StatsReads
import com.luk3rr.mind.core.store.SummaryCounts
import com.luk3rr.mind.core.store.Tally
import com.luk3rr.mind.core.store.TopicFigures
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val TODAY = "2026-03-10"

/** Statistics read from tables the test fills in; each part is what the database would have counted. */
private class Figures(
    val topics: TopicFigures = TopicFigures(emptyMap(), emptyMap(), emptyMap(), emptySet(), emptyMap()),
    val materials: MaterialFigures = MaterialFigures(emptyList(), emptyList(), emptyMap(), emptyMap(), emptySet()),
    val reviewed: List<ReviewedCard> = emptyList(),
    val confidence: List<ConfidenceTally> = emptyList(),
    val wrong: List<ConfidentWrong> = emptyList(),
    val days: PerDay = PerDay(emptyMap(), emptyMap()),
    val summary: SummaryCounts = SummaryCounts(0, 0, 0, 0, emptySet()),
) : StatsReads by EmptyStatsReads {
    override suspend fun topicFigures() = topics

    override suspend fun materialFigures(dueAt: String) = materials

    override suspend fun reviewedCards(firstDay: String) = reviewed

    override suspend fun confidenceTallies(firstDay: String) = confidence

    override suspend fun confidentWrong(firstDay: String, limit: Int) = wrong.take(limit)

    override suspend fun perDay(firstDay: String) = days

    override suspend fun summaryCounts(today: String) = summary
}

private suspend fun stats(figures: Figures, settings: Map<String, String> = emptyMap()): StatsApi =
    openCore(MemoryWorkspace(settings = settings, stats = figures)).stats

private val W = WorkspaceOnlyInput(1)

class StatsServiceTest {
    @Test
    fun daysAreCountedBackAndForthOnTheCalendar() {
        assertEquals("2026-03-11", addDays("2026-03-10", 1))
        assertEquals("2026-02-28", addDays("2026-03-01", -1))
        assertEquals("2024-02-29", addDays("2024-03-01", -1))
        assertEquals("2027-01-01", addDays("2026-12-31", 1))
    }

    @Test
    fun aStreakIsConsecutiveDaysAndTodayDoesNotBreakIt() {
        val days =
            setOf("2026-03-05", "2026-03-06", "2026-03-07", "2026-03-08", "2026-03-09", "2026-03-01", "2026-03-02")
        assertEquals(5 to 5, streaks(days, TODAY), "today is not over yet")
        assertEquals(6 to 6, streaks(days + TODAY, TODAY))
        assertEquals(0 to 4, streaks(days - "2026-03-09", TODAY), "yesterday missing breaks it")
        assertEquals(0 to 0, streaks(emptySet(), TODAY))
    }

    @Test
    fun theSummaryComparesTheDayToTheGoalAndCountsTheStreak() = runTest {
        val days = setOf("2026-03-08", "2026-03-09", TODAY)
        val figures = Figures(summary = SummaryCounts(45, 3, 200, 30, days))
        val summary = stats(figures, mapOf("daily_goal" to "40")).overview(W).data().summary
        assertEquals(48, summary.activityToday)
        assertEquals(40, summary.goal)
        assertTrue(summary.goalMet)
        assertEquals(3, summary.currentStreak)
        assertEquals(3, summary.longestStreak)
        val few = SummaryCounts(10, 0, 10, 0, setOf(TODAY))
        val short = stats(Figures(summary = few)).overview(W).data().summary
        assertEquals(false, short.goalMet)
    }

    @Test
    fun theTopicsAreListedWithTheirAccuracyAndTheOnesWithoutANameLast() = runTest {
        val topics =
            TopicFigures(
                cards = mapOf(1 to Tally(10, 9), 2 to Tally(4, 1), null to Tally(2, 2)),
                questions = mapOf(1 to Tally(5, 3), 2 to Tally(2, 0)),
                names = mapOf(1 to "biology", 2 to "Algebra", 3 to "Empty"),
                withItems = setOf(1, 2, null),
                sizes = mapOf(1 to (8 to 2), 2 to (3 to 1)),
            )
        val overview = stats(Figures(topics = topics)).overview(W).data()
        assertEquals(listOf("Algebra", "biology", "Empty", null), overview.topics.map { it.name })
        val biology = overview.topics.first { it.name == "biology" }
        assertEquals(15, biology.events)
        assertEquals(12.0 / 15, checkNotNull(biology.accuracy))
        assertEquals(0.9, checkNotNull(biology.cardAccuracy))
        assertEquals(false, biology.smallSample)
        assertEquals(8, biology.cards)
        val empty = overview.topics.first { it.name == "Empty" }
        assertNull(empty.accuracy)
        assertEquals(true, empty.smallSample)
        assertEquals(listOf("Algebra"), overview.weakest.map { it.name }, "below 70% with enough events")
    }

    @Test
    fun theRetentionCountsOnlyCardsThatWereInReviewAndRatedHardOrBetter() = runTest {
        val logs =
            listOf(
                ReviewedCard(TODAY, 3, """{"state":2}"""),
                ReviewedCard(TODAY, 1, """{"state":2}"""),
                ReviewedCard(TODAY, 4, """{"state":1}"""),
                ReviewedCard("2026-03-09", 2, """{"state":2}"""),
            )
        val retention = stats(Figures(reviewed = logs)).overview(W).data().retention
        assertEquals(3, retention.reviews)
        assertEquals(2.0 / 3, checkNotNull(retention.rate))
        assertEquals(30, retention.days.size)
        assertEquals(TODAY, retention.days.last().day)
        assertEquals(0.5, retention.days.last().rate)
        assertNull(retention.days.first().rate)
    }

    @Test
    fun theActivityAddsTheReviewsAndTheAnswersOfEachDay() = runTest {
        val days = PerDay(mapOf(TODAY to 12), mapOf(TODAY to 3, "2026-03-09" to 1))
        val activity = stats(Figures(days = days)).overview(W).data().activity
        assertEquals(30, activity.size)
        assertEquals(15, activity.last().total)
        assertEquals(1, activity[activity.size - 2].attempts)
    }

    @Test
    fun theCalibrationFlagsOverconfidenceOnlyWithEnoughAnswers() = runTest {
        val confidence =
            listOf(ConfidenceTally(1, 10, 3), ConfidenceTally(2, 10, 5), ConfidenceTally(3, 4, 0))
        val wrong = listOf(ConfidentWrong(2, "Physics", 4), ConfidentWrong(1, "Biology", 1))
        val calibration = stats(
            Figures(confidence = confidence, wrong = wrong),
        ).calibration(StatsCalibrationInput(1)).data()
        assertTrue(calibration.hasData)
        assertEquals(listOf(null, CalibrationFlag.OVERCONFIDENT, null), calibration.levels.map { it.flag })
        assertEquals(0.3, calibration.levels.first().rate)
        assertEquals(listOf("Physics", "Biology"), calibration.topics.map { it.name })
        val none = stats(Figures()).calibration(StatsCalibrationInput(1, 7)).data()
        assertEquals(false, none.hasData)
        assertNull(none.levels.first().rate)
    }

    @Test
    fun theMaterialsAreRankedByWhatNeedsAttentionAndTheFirstIsSuggested() = runTest {
        val items =
            listOf(
                MaterialItem(1, "card", "approved", 10),
                MaterialItem(2, "card", "approved", 10),
                MaterialItem(3, "card", "discarded", 10),
                MaterialItem(4, "question", "approved", 20),
                MaterialItem(5, "card", "draft", 30),
                MaterialItem(6, "card", "approved", 40),
            )
        val figures =
            MaterialFigures(
                materials = listOf(10 to "Notes", 20 to "algebra", 30 to "Draft only", 40 to "Done"),
                items = items,
                cardEvents = mapOf(1 to Tally(10, 4), 2 to Tally(0, 0), 6 to Tally(6, 6)),
                questionEvents = mapOf(4 to Tally(2, 1)),
                dueCards = setOf(2),
            )
        val materials = stats(Figures(materials = figures)).materials(W).data().materials
        val notes = materials.first { it.materialId == 10 }
        assertEquals(
            listOf(10, 3, 1, 1),
            listOf(notes.created, notes.cards, notes.discarded, notes.studied).let {
                listOf(it[0] + 8, it[1] + 1, it[2], it[3])
            },
        )
        assertEquals(1, notes.unseen)
        assertEquals(1, notes.due)
        assertEquals(MaterialFocus.WEAK, notes.focus, "40% with ten events is weak")
        assertTrue(notes.suggested)
        assertEquals(1, materials.count { it.suggested })
        val draft = materials.first { it.materialId == 30 }
        assertEquals(MaterialFocus.REVIEW, draft.focus)
        assertEquals(1, draft.toReview)
        val done = materials.first { it.materialId == 40 }
        assertNull(done.focus)
        assertEquals(0.0, done.priority)
        assertEquals(40, materials.last().materialId, "nothing to do goes last")
    }

    @Test
    fun withoutMaterialsThereIsNothingToSuggest() = runTest {
        assertTrue(stats(Figures()).materials(W).data().materials.isEmpty())
    }

    @Test
    fun topicsMaterialsAndTiesAreInTheNaturalOrderOfTheirNames() = runTest {
        val names = listOf("10. Dez", "1. Um", "2. Dois")
        val ordered = listOf("1. Um", "2. Dois", "10. Dez")
        val ids = names.indices.map { it + 1 }
        val tally = ids.associate { (it as Int?) to Tally(10, 1) }
        val topics = TopicFigures(tally, emptyMap(), ids.zip(names).toMap(), emptySet(), emptyMap())
        val materials = MaterialFigures(ids.zip(names), emptyList(), emptyMap(), emptyMap(), emptySet())
        val wrong = ids.zip(names).map { (id, name) -> ConfidentWrong(id, name, 1) }
        val api = stats(Figures(topics = topics, materials = materials, wrong = wrong))

        val overview = api.overview(W).data()
        assertEquals(ordered, overview.topics.map { it.name })
        assertEquals(ordered, overview.weakest.map { it.name })
        assertEquals(ordered, api.materials(W).data().materials.map { it.title })
        assertEquals(ordered, api.calibration(StatsCalibrationInput(1)).data().topics.map { it.name })
    }
}
