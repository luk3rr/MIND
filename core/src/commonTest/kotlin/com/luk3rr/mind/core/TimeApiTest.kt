/*
 * Filename: TimeApiTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.PausedReason
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeDeleteSessionInput
import com.luk3rr.mind.core.contract.TimeLeaveInput
import com.luk3rr.mind.core.contract.TimeSaveSettingsInput
import com.luk3rr.mind.core.contract.TimeSessionsInput
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeStartInput
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStatsInput
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.store.NewSession
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MINUTE = 60_000L
private const val DAY = 86_400_000L
private val W = WorkspaceOnlyInput(1)

private fun session(day: String, source: String, seconds: Int, topic: Int? = null, material: Int? = null) =
    NewSession("${day}T10:00:00.000Z", "${day}T10:10:00.000Z", seconds, source, day, material, topic)

private fun workspace() = MemoryWorkspace().also {
    it.topics = mapOf(1 to "Biology", 2 to "Physics")
    it.materials = mapOf(5 to "Notes")
    it.itemTopics = mapOf(30 to 2)
}

@OptIn(ExperimentalCoroutinesApi::class)
class TimeApiTest {
    private var now = TEST_NOW

    private suspend fun core(store: MemoryWorkspace = workspace()) = openCore(store) { now }

    @Test
    fun theTimerRunsAndEveryChangeIsAnnounced() = runTest {
        val core = core()
        val events = mutableListOf<TimeState>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { core.time.changes.toList(events) }
        assertEquals(TimeStatus.IDLE, core.time.state(W).data().status)
        val started = core.time.start(TimeStartInput(1, topicId = 1)).data()
        assertEquals(TimeStatus.RUNNING, started.status)
        assertEquals(1, started.topicId)
        now += 10 * MINUTE
        val running = core.time.state(W).data()
        assertEquals(600, running.activeSeconds)
        assertEquals(600, running.bySource.manual)
        assertEquals(600, running.todaySeconds)
        assertEquals(TimeStatus.PAUSED, core.time.pause(W).data().status)
        assertEquals(TimeStatus.RUNNING, core.time.resume(W).data().status)
        assertEquals(TimeStatus.IDLE, core.time.stop(W).data().status)
        val order = listOf(TimeStatus.RUNNING, TimeStatus.PAUSED, TimeStatus.RUNNING, TimeStatus.IDLE)
        assertEquals(order, events.map { it.status })
        job.cancel()
    }

    @Test
    fun aTopicThatDoesNotExistIsNotFoundAndNothingStarts() = runTest {
        val core = core()
        val failure = assertIs<Result.Fail>(core.time.start(TimeStartInput(1, topicId = 99)))
        assertEquals(ErrorCode.TOPIC_NOT_FOUND, failure.error.code)
        assertEquals(TimeStatus.IDLE, core.time.state(W).data().status)
    }

    @Test
    fun anInteractionCountsTheTopicOfTheCardAndTheMaterialBeingRead() = runTest {
        val core = core()
        core.time.activity(TimeActivityInput(1, ActivitySource.CARDS, itemId = 30))
        assertEquals(2, core.time.state(W).data().topicId)
        core.time.activity(TimeActivityInput(1, ActivitySource.READING, materialId = 5))
        val reading = core.time.state(W).data()
        assertEquals(5, reading.materialId)
        assertEquals(TimeSource.READING, reading.source)
        core.time.activity(TimeActivityInput(1, ActivitySource.READING, materialId = 77))
        assertNull(core.time.state(W).data().materialId, "a material that does not exist is left out")
    }

    @Test
    fun withTheAutomaticCountingOffAnInteractionCountsNothing() = runTest {
        val core = core()
        core.timeReport.saveSettings(TimeSaveSettingsInput(1, autoEnabled = false))
        core.time.activity(TimeActivityInput(1, ActivitySource.CARDS))
        assertEquals(TimeStatus.IDLE, core.time.state(W).data().status)
    }

    @Test
    fun blurTickAndShutdownGoThroughTheSameApi() = runTest {
        val core = core()
        core.time.activity(TimeActivityInput(1, ActivitySource.CARDS))
        now += MINUTE
        core.time.blur()
        assertEquals(TimeStatus.PAUSED, core.time.state(W).data().status)
        core.time.activity(TimeActivityInput(1, ActivitySource.CARDS))
        now += 40_000
        core.time.tick()
        core.time.shutdown(W)
        assertEquals(TimeStatus.IDLE, core.time.state(W).data().status)
    }

    @Test
    fun theSettingsAreReadSavedAndAnnounced() = runTest {
        val core = core()
        assertEquals(60, core.timeReport.settings(W).data().dailyGoalMin)
        val saved = core.timeReport.saveSettings(TimeSaveSettingsInput(1, 90, 60, false)).data()
        assertEquals(listOf(90, 60, false), listOf(saved.dailyGoalMin, saved.idleSeconds, saved.autoEnabled))
        val refused = assertIs<Result.Fail>(core.timeReport.saveSettings(TimeSaveSettingsInput(1, 601, 10)))
        assertEquals("Configuração de tempo inválida.", refused.error.message)
        assertEquals(listOf("dailyGoalMin", "idleSeconds"), refused.error.fields?.map { it.field })
        assertEquals(90, core.timeReport.settings(W).data().dailyGoalMin)
    }

    @Test
    fun theStatisticsAddUpTheTimeByDayTopicAndMaterial() = runTest {
        val store = workspace()
        val today = "2026-03-10"
        val yesterday = "2026-03-09"
        store.write {
            insertSession(session(today, "cards", 600, topic = 1))
            insertSession(session(today, "manual", 300, topic = 2))
            insertSession(session(yesterday, "reading", 900, material = 5))
            insertSession(session(yesterday, "cards", 100))
            insertSession(session("2026-02-01", "cards", 5000))
        }
        val stats = core(store).timeReport.stats(TimeStatsInput(1, 7)).data()
        assertEquals(1_900, stats.totalSeconds)
        assertEquals(271, stats.avgPerDaySeconds)
        assertEquals(yesterday, checkNotNull(stats.bestDay).day)
        assertEquals(7, stats.byDay.size)
        val perDay = stats.byDay.takeLast(2).map { it.cards + it.practice + it.reading + it.manual }
        assertEquals(listOf(900 + 100, 600 + 300), perDay)
        assertEquals(listOf(null, 1, 2), stats.byTopic.map { it.topicId }, "most time first: 1000, 600, 300")
        assertEquals(5, stats.byMaterial.single().materialId)
        assertNull(core(MemoryWorkspace()).timeReport.stats(TimeStatsInput(1, 30)).data().bestDay)
    }

    @Test
    fun theSessionsComeNewestFirstWithTheNamesOfTheirTopicAndMaterial() = runTest {
        val store = workspace()
        store.write {
            insertSession(session("2026-03-09", "cards", 60, topic = 1))
            insertSession(session("2026-03-10", "reading", 120, material = 5))
        }
        val list = core(store).timeReport.sessions(TimeSessionsInput(1, 5)).data().sessions
        assertEquals(listOf(2, 1), list.map { it.id })
        assertEquals("Notes", list.first().materialTitle)
        assertEquals("Biology", list.last().topicName)
        assertEquals(1, core(store).timeReport.sessions(TimeSessionsInput(1, 1)).data().sessions.size)
        assertEquals(2, core(store).timeReport.sessions(TimeSessionsInput(1)).data().sessions.size)
    }

    @Test
    fun anIntervalCanBeDeletedExceptTheOneStillOpen() = runTest {
        val store = workspace()
        store.write { insertSession(session("2026-03-09", "cards", 60)) }
        val core = core(store)
        val missing = assertIs<Result.Fail>(core.timeReport.deleteSession(TimeDeleteSessionInput(1, 99)))
        assertEquals(ErrorCode.SESSION_NOT_FOUND, missing.error.code)
        core.time.start(TimeStartInput(1))
        val open = assertIs<Result.Fail>(core.timeReport.deleteSession(TimeDeleteSessionInput(1, 2)))
        assertEquals("Encerre a sessão antes de apagar este intervalo.", open.error.message)
        assertIs<Result.Ok<*>>(core.timeReport.deleteSession(TimeDeleteSessionInput(1, 1)))
        assertTrue(store.intervals.none { it.id == 1L })
    }

    @Test
    fun theTimerIsKeptApartPerWorkspaceAndANotOpenOneIsNotFound() = runTest {
        val core = core()
        now += DAY
        val other = WorkspaceOnlyInput(2)
        assertEquals(ErrorCode.WORKSPACE_NOT_FOUND, assertIs<Result.Fail>(core.time.state(other)).error.code)
        assertEquals(ErrorCode.WORKSPACE_NOT_FOUND, assertIs<Result.Fail>(core.time.shutdown(other)).error.code)
    }

    @Test
    fun theReadingLimitIsASettingOfTheDevice() = runTest {
        val core = core()
        assertEquals(600, core.timeReport.settings(W).data().readingIdleSeconds)
        val saved = core.timeReport.saveSettings(TimeSaveSettingsInput(1, readingIdleSeconds = 900)).data()
        assertEquals(900, saved.readingIdleSeconds)
        assertEquals(900, core.timeReport.settings(W).data().readingIdleSeconds)
        val refused =
            assertIs<Result.Fail>(core.timeReport.saveSettings(TimeSaveSettingsInput(1, readingIdleSeconds = 5)))
        assertEquals(listOf("readingIdleSeconds"), refused.error.fields?.map { it.field })
    }

    @Test
    fun theTimeAfterTheLimitIsOfferedAndCanBeCounted() = runTest {
        val core = core()
        core.time.activity(TimeActivityInput(1, ActivitySource.READING, materialId = 5))
        repeat(15 * 12) {
            now += 5_000
            core.time.tick()
        }
        core.time.activity(TimeActivityInput(1, ActivitySource.READING, materialId = 5))
        assertEquals(300, core.time.state(W).data().missedSeconds)
        assertEquals(900, core.time.acceptMissed(W).data().todaySeconds)
        assertNull(core.time.dismissMissed(W).data().missedSeconds)
    }

    @Test
    fun leavingTheReaderPausesWithTheReason() = runTest {
        val core = core()
        core.time.activity(TimeActivityInput(1, ActivitySource.READING, materialId = 5))
        core.time.leave(TimeLeaveInput(1, ActivitySource.READING, 5))
        assertEquals(PausedReason.LEFT, core.time.state(W).data().pausedReason)
    }
}
