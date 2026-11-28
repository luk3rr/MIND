/*
 * Filename: ReviewServiceTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.clock.UTC
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudySaveSettingsInput
import com.luk3rr.mind.core.store.CardScheduleRow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 2026-03-10T15:00:00.000Z. */
private const val NOW = 1_773_154_800_000L
private const val SECONDS = 4_200

private fun rate(itemId: Int, rating: Int, durationMs: Int? = null) = StudyRateInput(1, itemId, rating, durationMs)

private fun workspace() = MemoryWorkspace(
    items = listOf(cardItem(1), cardItem(2), cardItem(3, status = "draft"), cardItem(4, kind = "question")),
)

class ReviewServiceTest {
    private var now = NOW
    private val service = ReviewService({ now }, UTC)

    @Test
    fun ratingANewCardSavesItsScheduleAndALogLine() = runTest {
        val store = workspace()
        assertIs<Result.Ok<*>>(service.rate(store, rate(1, 3, SECONDS)))
        val state = checkNotNull(store.states[1])
        assertEquals(1, state.reps)
        assertEquals(1, state.state)
        assertEquals("2026-03-10T15:00:00.000Z", store.updatedAt[1])
        val line = store.reviews.single()
        assertEquals(3, line.rating)
        assertEquals("2026-03-10", line.day)
        assertEquals(SECONDS.toLong(), line.durationMs)
        assertNull(line.previousStateJson)
    }

    @Test
    fun ratingAgainKeepsTheStateItHadInTheLog() = runTest {
        val store = workspace()
        service.rate(store, rate(1, 3))
        now += 10 * 60_000
        service.rate(store, rate(1, 3))
        val second = store.reviews.last()
        val previous = checkNotNull(second.previousStateJson)
        assertTrue(previous.startsWith("""{"fsrsJson":""") && previous.contains(""","reps":1,"""), previous)
        assertEquals(2, store.states.getValue(1).reps)
    }

    @Test
    fun anUnknownItemIsNotFound() = runTest {
        val failure = assertIs<Result.Fail>(service.rate(workspace(), rate(99, 3)))
        assertEquals(ErrorCode.ITEM_NOT_FOUND, failure.error.code)
        assertEquals("Não existe item com id 99.", failure.error.message)
    }

    @Test
    fun onlyApprovedCardsAreStudied() = runTest {
        for (id in listOf(3, 4)) {
            val failure = assertIs<Result.Fail>(service.rate(workspace(), rate(id, 3)))
            assertEquals(ErrorCode.VALIDATION_ERROR, failure.error.code)
            assertEquals("Só cards aprovados podem ser estudados.", failure.error.message)
        }
    }

    @Test
    fun aRatingThatFailsInTheMiddleLeavesNothing() = runTest {
        val store = workspace()
        service.rate(store, rate(1, 3))
        val before = store.states
        assertFailsWith<IllegalStateException> {
            store.write {
                saveCardState(CardScheduleRow(2, "{}", "d", 1, 1, 0), "t")
                error("disk full")
            }
        }
        assertEquals(before, store.states)
        assertEquals(1, store.reviews.size)
    }

    @Test
    fun undoingTheFirstRatingMakesTheCardNewAgain() = runTest {
        val store = workspace()
        service.rate(store, rate(1, 3))
        val undone = assertIs<Result.Ok<*>>(service.undo(store)).data
        assertEquals(1, (undone as com.luk3rr.mind.core.contract.StudyUndoOutput).itemId)
        assertNull(store.states[1])
        assertTrue(store.reviews.isEmpty())
    }

    @Test
    fun undoingALaterRatingRestoresTheEarlierSchedule() = runTest {
        val store = workspace()
        service.rate(store, rate(1, 3))
        val first = store.states.getValue(1)
        now += 10 * 60_000
        service.rate(store, rate(1, 4))
        assertTrue(store.states.getValue(1) != first)
        service.undo(store)
        assertEquals(first, store.states.getValue(1))
        assertEquals(1, store.reviews.size)
    }

    @Test
    fun undoingWithoutReviewsAnswersNothing() = runTest {
        val result = assertIs<Result.Ok<com.luk3rr.mind.core.contract.StudyUndoOutput>>(service.undo(workspace()))
        assertNull(result.data.itemId)
    }

    @Test
    fun theSettingsOfTheWorkspaceChangeTheSchedule() = runTest {
        val plain = workspace()
        val tuned = MemoryWorkspace(
            items = listOf(cardItem(1)),
            settings = mapOf(
                "learning_steps" to "5m",
                "enable_fuzz" to "false",
            ),
        )
        service.rate(plain, rate(1, 3))
        service.rate(tuned, rate(1, 3))
        assertTrue(plain.states.getValue(1).due != tuned.states.getValue(1).due)
    }

    @Test
    fun savingSettingsStoresTheValidOnesAndNamesTheWrongOnes() = runTest {
        val store = workspace()
        val saved = assertIs<Result.Ok<com.luk3rr.mind.core.contract.StudySettingsInfo>>(
            StudySettingsRules.save(
                store,
                StudySaveSettingsInput(
                    1,
                    newPerDay = 5,
                    dailyGoal = 30,
                    desiredRetention = 0.85,
                    maximumInterval = 365,
                    learningSteps = "2m, 20m",
                    relearningSteps = "15m",
                    enableFuzz = false,
                ),
            ),
        ).data
        assertEquals(5, saved.newPerDay)
        assertEquals("2m 20m", saved.learningSteps)
        assertEquals("0.85", store.settings["desired_retention"])
        assertEquals(false, saved.enableFuzz)

        val wrong =
            StudySettingsRules.save(
                store,
                StudySaveSettingsInput(
                    1,
                    newPerDay = 501,
                    dailyGoal = 0,
                    desiredRetention = 1.2,
                    maximumInterval = 0,
                    learningSteps = "x",
                    relearningSteps = "1m ".repeat(6),
                ),
            )
        val failure = assertIs<Result.Fail>(wrong)
        assertEquals("Configurações de estudo inválidas.", failure.error.message)
        assertEquals(
            listOf("newPerDay", "dailyGoal", "desiredRetention", "maximumInterval", "learningSteps", "relearningSteps"),
            failure.error.fields?.map { it.field },
        )
        assertEquals(5, StudySettingsRules.read(store).newPerDay, "the refused update changed nothing")
    }

    @Test
    fun theDefaultsAreWhatAWorkspaceStartsWith() = runTest {
        val defaults = StudySettingsRules.defaults()
        assertEquals(20, defaults.newPerDay)
        assertEquals(40, defaults.dailyGoal)
        assertEquals(0.9, defaults.desiredRetention)
        assertEquals(36_500, defaults.maximumInterval)
        assertEquals("1m 10m", defaults.learningSteps)
        assertEquals("10m", defaults.relearningSteps)
        assertTrue(defaults.enableFuzz)
        assertEquals(defaults, StudySettingsRules.read(workspace()))
    }
}
