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
private const val IDLE = 120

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
        write { engine.pause(this) }
        assertEquals(PausedReason.MANUAL, engine.pausedReason)
        assertEquals(600, store.intervals.single().seconds)
        advance(5)
        write { engine.resume(this) }
        advance(10)
        write { engine.stop(this) }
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
        write { engine.pause(this) }
        write { engine.pause(this) }
        write { engine.resume(this) }
        write { engine.resume(this) }
        write { engine.stop(this) }
        write { engine.stop(this) }
        assertEquals(2, store.intervals.size)
    }

    @Test
    fun anInteractionStartsTheAutomaticCountingAndAnotherSourceStartsAnotherInterval() = runTest {
        write { engine.activity(this, TimeSource.CARDS, 7, null, IDLE) }
        assertEquals(TimeMode.AUTO, engine.mode)
        assertEquals(7, engine.topicId)
        advance(0, 30)
        write { engine.activity(this, TimeSource.CARDS, 7, null, IDLE) }
        assertEquals(1, store.intervals.size, "the same source keeps the interval")
        advance(0, 30)
        write { engine.activity(this, TimeSource.READING, null, 9, IDLE) }
        assertEquals(2, store.intervals.size)
        assertEquals(60, store.intervals.first().seconds)
        assertEquals(9, engine.materialId)
    }

    @Test
    fun theManualTimerAbsorbsTheActivityAndAHandPauseCountsNothing() = runTest {
        write { engine.start(this, null, IDLE) }
        write { engine.activity(this, TimeSource.CARDS, null, null, IDLE) }
        assertEquals(1, store.intervals.size)
        write { engine.pause(this) }
        advance(1)
        write { engine.activity(this, TimeSource.CARDS, null, null, IDLE) }
        assertEquals(TimeStatus.PAUSED, engine.status)
    }

    @Test
    fun losingFocusPausesTheAutomaticCountingAndTheNextInteractionResumesIt() = runTest {
        write { engine.activity(this, TimeSource.CARDS, null, null, IDLE) }
        advance(1)
        write { engine.blur(this, IDLE) }
        assertEquals(PausedReason.BLUR, engine.pausedReason)
        advance(1)
        write { engine.activity(this, TimeSource.CARDS, null, null, IDLE) }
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
    fun idlenessPausesAtTheLastInteractionAndALongPauseEndsTheSession() = runTest {
        write { engine.activity(this, TimeSource.CARDS, null, null, IDLE) }
        advance(0, 10)
        write { engine.activity(this, TimeSource.CARDS, null, null, IDLE) }
        advance(5)
        write { engine.expire(this, IDLE) }
        assertEquals(PausedReason.IDLE, engine.pausedReason)
        assertEquals(10, store.intervals.single().seconds, "counted up to the last interaction")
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
        write { engine.flush(this) }
        assertEquals(2, store.intervals.size)
        assertEquals(first, store.intervals.first().row.day)
        assertTrue(store.intervals.last().row.day != first)
        write { engine.flush(this) }
        assertEquals(2, store.intervals.size)
    }

    @Test
    fun shuttingDownClosesTheIntervalAtTheLastInteraction() = runTest {
        write { engine.shutdown(this) }
        write { engine.activity(this, TimeSource.CARDS, null, null, IDLE) }
        advance(1)
        write { engine.shutdown(this) }
        assertEquals(TimeStatus.IDLE, engine.status)
        assertEquals(0, store.intervals.single().seconds)
        write { engine.start(this, null, IDLE) }
        advance(2)
        write { engine.shutdown(this) }
        assertEquals(120, store.intervals.last().seconds, "a manual interval runs to the end")
    }

    @Test
    fun touchTellsTheScreensAboutAChangeTheEngineDoesNotKnow() {
        assertFalse(engine.takeChanged())
        engine.touch()
        assertTrue(engine.takeChanged())
    }
}
