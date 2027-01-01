/*
 * Filename: TimeEngineTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.time

import com.luk3rr.mind.core.clock.UTC
import com.luk3rr.mind.core.contract.PausedReason
import com.luk3rr.mind.core.contract.TimeMode
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 2026-03-10T15:00:00.000Z. */
private const val START = 1_773_154_800_000L
private const val MINUTE = 60_000L
private val IDLE = TimeLimits(studySeconds = 120, readingSeconds = 600)

class TimeEngineTest {
    private var now = START
    private val engine = TimeEngine({ now }, UTC)
    private val store = MemoryWorkspace()

    private suspend fun write(step: WorkspaceWriter.() -> Unit) = store.write { step() }

    private fun advance(minutes: Long, seconds: Long = 0) {
        now += minutes * MINUTE + seconds * 1_000
    }

    @Test
    fun theManualTimerCountsPausesResumesAndStops() = runTest {
        write { engine.start(this, null, IDLE) }
        assertEquals(TimeStatus.RUNNING, engine.status)
        assertEquals(TimeMode.MANUAL, engine.mode)
        advance(10)
        write { engine.pause(this, IDLE) }
        assertEquals(PausedReason.MANUAL, engine.pausedReason)
        assertEquals(600, store.intervals.single().seconds)
        advance(5)
        write { engine.resume(this, IDLE) }
        advance(10)
        write { engine.stop(this, IDLE) }
        assertEquals(TimeStatus.IDLE, engine.status)
        assertEquals(listOf(600, 600), store.intervals.map { it.seconds })
        assertTrue(engine.takeChanged())
        assertFalse(engine.takeChanged())
    }

    @Test
    fun startingWhileSomethingRunsChangesNothing() = runTest {
        write { engine.start(this, 3, IDLE) }
        write { engine.start(this, 4, IDLE) }
        assertEquals(1, store.intervals.size)
        assertEquals(3, engine.topicId)
        write { engine.pause(this, IDLE) }
        write { engine.pause(this, IDLE) }
        write { engine.resume(this, IDLE) }
        write { engine.resume(this, IDLE) }
        write { engine.stop(this, IDLE) }
        write { engine.stop(this, IDLE) }
        assertEquals(2, store.intervals.size)
    }

    @Test
    fun anInteractionStartsTheAutomaticCountingAndAnotherSourceStartsAnotherInterval() = runTest {
        write { engine.activity(this, TimeTarget(TimeSource.CARDS, 7, null), IDLE) }
        assertEquals(TimeMode.AUTO, engine.mode)
        assertEquals(7, engine.topicId)
        advance(0, 30)
        write { engine.activity(this, TimeTarget(TimeSource.CARDS, 7, null), IDLE) }
        assertEquals(1, store.intervals.size, "the same source keeps the interval")
        advance(0, 30)
        write { engine.activity(this, TimeTarget(TimeSource.READING, null, 9), IDLE) }
        assertEquals(2, store.intervals.size)
        assertEquals(60, store.intervals.first().seconds)
        assertEquals(9, engine.materialId)
    }

    @Test
    fun theManualTimerAbsorbsTheActivityAndAHandPauseCountsNothing() = runTest {
        write { engine.start(this, null, IDLE) }
        write { engine.activity(this, TimeTarget(TimeSource.CARDS, null, null), IDLE) }
        assertEquals(1, store.intervals.size)
        write { engine.pause(this, IDLE) }
        advance(1)
        write { engine.activity(this, TimeTarget(TimeSource.CARDS, null, null), IDLE) }
        assertEquals(TimeStatus.PAUSED, engine.status)
    }

    @Test
    fun losingFocusPausesTheAutomaticCountingAndTheNextInteractionResumesIt() = runTest {
        write { engine.activity(this, TimeTarget(TimeSource.CARDS, null, null), IDLE) }
        advance(1)
        write { engine.blur(this, IDLE) }
        assertEquals(PausedReason.BLUR, engine.pausedReason)
        advance(1)
        write { engine.activity(this, TimeTarget(TimeSource.CARDS, null, null), IDLE) }
        assertEquals(TimeStatus.RUNNING, engine.status)
        assertEquals(2, store.intervals.size)
        write { engine.blur(this, IDLE) }
        write { engine.blur(this, IDLE) }
        assertEquals(PausedReason.BLUR, engine.pausedReason)
    }

    @Test
    fun aBlurWithNothingAutomaticRunningDoesNothing() = runTest {
        write { engine.blur(this, IDLE) }
        write { engine.start(this, null, IDLE) }
        write { engine.blur(this, IDLE) }
        assertEquals(TimeStatus.RUNNING, engine.status)
    }

    @Test
    fun idlenessCountsUpToTheLimitAndALongPauseEndsTheSession() = runTest {
        write { engine.activity(this, TimeTarget(TimeSource.CARDS, null, null), IDLE) }
        advance(0, 10)
        write { engine.activity(this, TimeTarget(TimeSource.CARDS, null, null), IDLE) }
        advance(5)
        write { engine.expire(this, IDLE) }
        assertEquals(PausedReason.IDLE, engine.pausedReason)
        assertEquals(130, store.intervals.single().seconds, "counted up to the limit after the last sign")
        advance(15)
        write { engine.expire(this, IDLE) }
        assertEquals(TimeStatus.IDLE, engine.status)
        assertNull(engine.mode)
    }

    @Test
    fun theTickSavesTheOpenIntervalOnceInAWhile() = runTest {
        write { engine.start(this, null, IDLE) }
        advance(0, 10)
        write { engine.tick(this, IDLE) }
        assertEquals(0, store.intervals.single().seconds, "too soon to save")
        advance(0, 25)
        write { engine.tick(this, IDLE) }
        assertEquals(35, store.intervals.single().seconds)
    }

    @Test
    fun savingAcrossTheTurnoverOfTheStudyDayStartsANewInterval() = runTest {
        now = START - 11 * 3_600_000L - 30 * MINUTE
        write { engine.start(this, null, IDLE) }
        val first = store.intervals.single().row.day
        advance(40)
        write { engine.save(this, IDLE) }
        assertEquals(2, store.intervals.size)
        assertEquals(first, store.intervals.first().row.day)
        assertTrue(store.intervals.last().row.day != first)
        write { engine.save(this, IDLE) }
        assertEquals(2, store.intervals.size)
    }

    @Test
    fun shuttingDownClosesTheInterval() = runTest {
        write { engine.shutdown(this, IDLE) }
        write { engine.activity(this, TimeTarget(TimeSource.CARDS, null, null), IDLE) }
        advance(1)
        write { engine.shutdown(this, IDLE) }
        assertEquals(TimeStatus.IDLE, engine.status)
        assertEquals(60, store.intervals.single().seconds)
        write { engine.start(this, null, IDLE) }
        advance(2)
        write { engine.shutdown(this, IDLE) }
        assertEquals(120, store.intervals.last().seconds, "a manual interval runs to the end")
    }

    @Test
    fun touchTellsTheScreensAboutAChangeTheEngineDoesNotKnow() {
        assertFalse(engine.takeChanged())
        engine.touch()
        assertTrue(engine.takeChanged())
    }

    private suspend fun read(material: Int = 1) =
        write { engine.activity(this, TimeTarget(TimeSource.READING, null, material), IDLE) }

    private fun total() = store.intervals.sumOf { it.seconds }

    /** The app ticks while time goes by. */
    private suspend fun idle(minutes: Long) = repeat((minutes * 12).toInt()) {
        advance(0, 5)
        write { engine.tick(this, IDLE) }
    }

    @Test
    fun anHourOfSlowReadingIsCountedWhole() = runTest {
        repeat(12) {
            read()
            idle(5)
        }
        write { engine.stop(this, IDLE) }
        assertEquals(3_600, total())
        assertTrue(engine.missed.isEmpty())
    }

    @Test
    fun whatGoesByAfterTheLimitIsOfferedWhenThePersonReturns() = runTest {
        read()
        idle(15)
        assertEquals(PausedReason.IDLE, engine.pausedReason)
        idle(10)
        assertEquals(600, total())
        assertTrue(engine.missed.isEmpty(), "nothing is offered before the person is back")
        read()
        assertEquals(15 * MINUTE, engine.missed.single().millis)
        write { engine.acceptMissed(this) }
        assertEquals(1_500, total())
        assertTrue(engine.missed.isEmpty())
        write { engine.acceptMissed(this) }
        assertEquals(1_500, total(), "counted once")
    }

    @Test
    fun aRefusedStretchIsNotCounted() = runTest {
        read()
        idle(25)
        read()
        write { engine.dismissMissed() }
        assertTrue(engine.missed.isEmpty())
        assertEquals(600, total())
    }

    @Test
    fun aVeryShortOrVeryLongAbsenceOffersNothing() = runTest {
        read()
        idle(10)
        advance(0, 30)
        read()
        assertTrue(engine.missed.isEmpty())
        idle(90)
        read()
        assertTrue(engine.missed.isEmpty())
    }

    @Test
    fun aSleepingComputerCountsNothingAndOffersNothing() = runTest {
        read()
        idle(2)
        advance(8 * 60)
        write { engine.tick(this, IDLE) }
        assertEquals(120, total())
        read()
        assertTrue(engine.missed.isEmpty())
    }

    @Test
    fun stoppingPausingOrSavingAfterAGapCountsNoMoreThanTheLimit() = runTest {
        val closings: List<WorkspaceWriter.() -> Unit> = listOf(
            { engine.stop(this, IDLE) },
            { engine.pause(this, IDLE) },
            { engine.shutdown(this, IDLE) },
            { engine.save(this, IDLE) },
            { engine.blur(this, IDLE) },
        )
        for (close in closings) {
            val before = total()
            read()
            advance(8 * 60)
            write(close)
            assertEquals(before + 600, total())
            write { engine.stop(this, IDLE) }
        }
    }

    @Test
    fun savingAfterTheStudyDayTurnedWhileIdleKeepsTheLimit() = runTest {
        now = START - 11 * 3_600_000L - 30 * MINUTE
        read()
        advance(8 * 60)
        write { engine.save(this, IDLE) }
        assertEquals(600, total())
        assertEquals(1, store.intervals.size)
    }

    @Test
    fun readingOnAcrossTheTurnoverOfTheDayLosesNothing() = runTest {
        now = START - 11 * 3_600_000L - 30 * MINUTE
        repeat(12) {
            read()
            idle(5)
        }
        write { engine.stop(this, IDLE) }
        assertEquals(3_600, total())
        assertEquals(2, store.intervals.map { it.row.day }.distinct().size)
    }

    @Test
    fun leavingTheReaderStopsTheCounting() = runTest {
        read()
        idle(3)
        write { engine.leave(this, TimeTarget(TimeSource.READING, materialId = 2), IDLE) }
        assertEquals(TimeStatus.RUNNING, engine.status, "another document was left")
        write { engine.leave(this, TimeTarget(TimeSource.CARDS), IDLE) }
        assertEquals(TimeStatus.RUNNING, engine.status)
        write { engine.leave(this, TimeTarget(TimeSource.READING, materialId = 1), IDLE) }
        assertEquals(PausedReason.LEFT, engine.pausedReason)
        idle(3)
        assertEquals(180, total())
    }

    @Test
    fun leavingAfterTheLimitOffersTheRest() = runTest {
        read()
        idle(20)
        write { engine.leave(this, TimeTarget(TimeSource.READING, materialId = 1), IDLE) }
        assertEquals(10 * MINUTE, engine.missed.single().millis)
    }

    @Test
    fun cardsKeepTheirShorterLimit() = runTest {
        write { engine.activity(this, TimeTarget(TimeSource.CARDS), IDLE) }
        idle(10)
        assertEquals(120, total())
    }

    @Test
    fun goingToStudyElsewhereStopsThisTimer() = runTest {
        write { engine.start(this, null, IDLE) }
        advance(2)
        write { engine.yield(this, IDLE) }
        assertEquals(PausedReason.LEFT, engine.pausedReason)
        assertEquals(120, total())
    }
}
