/*
 * Filename: FsrsUnitTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.fsrs

import com.luk3rr.mind.core.study.CardSchedule
import com.luk3rr.mind.core.study.CardState
import com.luk3rr.mind.core.study.Rating
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val START = 1_768_035_600_000L // 2026-01-10T09:00:00.000Z
private const val DAY = 86_400_000L

class FsrsUnitTest {
    @Test
    fun formatsAndParsesIsoDatesLikeJavaScript() {
        assertEquals("1970-01-01T00:00:00.000Z", Iso.format(0))
        assertEquals("1969-12-31T23:59:59.999Z", Iso.format(-1))
        assertEquals("2026-01-10T09:00:00.000Z", Iso.format(START))
        assertEquals(START, Iso.parse("2026-01-10T09:00:00.000Z"))
        assertEquals(START, Iso.parse("2026-01-10T09:00:00Z"))
        assertEquals(START + 120, Iso.parse("2026-01-10T09:00:00.12Z"))
        assertEquals(START + 5, Iso.parse("2026-01-10T09:00:00.005Z"))
        assertFailsWith<IllegalArgumentException> { Iso.parse("not a date") }
    }

    @Test
    fun writesWholeNumbersWithoutAFraction() {
        val card = FsrsCard(START, 2.0, 5.5, 3, 4, 1, 0, CardState.REVIEW, null)
        val json = FsrsCardJson.serialize(card)
        assertTrue(json.contains("\"stability\":2,"))
        assertTrue(json.contains("\"difficulty\":5.5,"))
        assertTrue(json.endsWith("\"last_review\":null}"))
        assertEquals(card, FsrsCardJson.parse(json))
    }

    @Test
    fun readsACardWithoutLearningStepsOrLastReview() {
        val card =
            FsrsCardJson.parse(
                """{"due":"2026-01-10T09:00:00.000Z","stability":1,"difficulty":2,""" +
                    """"scheduled_days":0,"reps":0,"lapses":0,"state":0}""",
            )
        assertEquals(0, card.learningSteps)
        assertEquals(null, card.lastReviewMs)
    }

    @Test
    fun convertsLearningStepsToMinutes() {
        assertEquals(10.0, stepMinutes("10m"))
        assertEquals(60.0, stepMinutes("1h"))
        assertEquals(2880.0, stepMinutes("2d"))
        assertFailsWith<IllegalArgumentException> { stepMinutes("m") }
        assertFailsWith<IllegalArgumentException> { stepMinutes("xm") }
        assertFailsWith<IllegalArgumentException> { stepMinutes("5s") }
    }

    @Test
    fun plansTheStepsOfEachState() {
        val parameters = FsrsParameters()
        assertEquals(setOf(1, 2, 3), learningSteps(parameters, CardState.NEW, 0).keys)
        assertEquals(setOf(1, 2), learningSteps(parameters, CardState.LEARNING, 1).keys)
        assertEquals(setOf(1), learningSteps(parameters, CardState.REVIEW, 0).keys)
        assertTrue(learningSteps(parameters, CardState.LEARNING, 5).isEmpty())
        assertTrue(learningSteps(FsrsParameters(learningSteps = emptyList()), CardState.NEW, 0).isEmpty())
        val single = learningSteps(FsrsParameters(learningSteps = listOf("10m")), CardState.NEW, 0)
        assertEquals(15.0, single.getValue(2).scheduledMinutes)
    }

    @Test
    fun keepsTheIntervalsApartAndUnderTheMaximum() {
        assertEquals(listOf(1, 2, 3), scheduleDays(listOf(1, 1, 1), 100))
        assertEquals(listOf(0, 0, 0), scheduleDays(listOf(0, 0, 0), 100))
        assertEquals(listOf(10, 10, 10), scheduleDays(listOf(10, 11, 12), 10))
    }

    @Test
    fun withoutLearningStepsTheFirstReviewGoesStraightToReview() {
        val engine = FsrsEngine(FsrsParameters(learningSteps = emptyList()))
        val card = engine.next(FsrsCard.empty(START), START, 3)
        assertEquals(CardState.REVIEW, card.state)
        assertTrue(card.scheduledDays >= 1)
        assertEquals(START + card.scheduledDays * DAY, card.dueMs)
    }

    @Test
    fun aStepOfADayOrMoreMakesTheCardDueInDays() {
        val engine = FsrsEngine(FsrsParameters(learningSteps = listOf("2d")))
        val card = engine.next(FsrsCard.empty(START), START, 1)
        assertEquals(CardState.REVIEW, card.state)
        assertEquals(2, card.scheduledDays)
    }

    @Test
    fun rejectsAnInvalidRatingAndAnInvalidRetention() {
        val engine = FsrsEngine()
        assertFailsWith<IllegalArgumentException> { engine.next(FsrsCard.empty(START), START, 0) }
        assertFailsWith<IllegalArgumentException> { engine.next(FsrsCard.empty(START), START, 5) }
        assertFailsWith<IllegalArgumentException> { Fsrs6().nextInterval(3.0, 0.0) }
    }

    @Test
    fun refusesAnInvalidMemoryState() {
        val broken = FsrsCard(START, 0.0, 0.5, 0, 1, 0, 0, CardState.REVIEW, START)
        assertFailsWith<IllegalArgumentException> { FsrsEngine().next(broken, START + DAY, 3) }
    }

    @Test
    fun countsALapseOnlyWhenACardInReviewIsForgotten() {
        val scheduler = FsrsScheduler()
        var state: CardSchedule? = null
        var now = START
        for (rating in listOf(Rating.GOOD, Rating.GOOD, Rating.GOOD, Rating.GOOD)) {
            state = scheduler.review(state, rating, now)
            now = Iso.parse(state.due) + DAY
        }
        val reviewed = checkNotNull(state)
        assertEquals(CardState.REVIEW, reviewed.state)
        assertEquals(0, reviewed.lapses)
        val forgotten = scheduler.review(reviewed, Rating.AGAIN, now)
        assertEquals(1, forgotten.lapses)
        assertEquals(CardState.RELEARNING, forgotten.state)
        assertEquals(reviewed.reps + 1, forgotten.reps)
        val inRelearning = scheduler.review(forgotten, Rating.AGAIN, Iso.parse(forgotten.due))
        assertEquals(1, inRelearning.lapses)
    }

    @Test
    fun theRatingNumbersAreTheStoredOnes() {
        assertEquals(listOf(1, 2, 3, 4), Rating.entries.map { it.value })
        assertEquals(Rating.EASY, Rating.of(4))
    }
}
