/*
 * Filename: BookTimeTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.BookActivityInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeDeleteSessionInput
import com.luk3rr.mind.core.contract.TimeEditSessionInput
import com.luk3rr.mind.core.contract.TimeSaveSettingsInput
import com.luk3rr.mind.core.contract.TimeSessionsInput
import com.luk3rr.mind.core.contract.TimeStartInput
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStatsInput
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val START = 1_773_154_800_000L
private const val MINUTE = 60_000L
private const val BOOK = "book-1"

private fun <T> Result<T>.data(): T {
    if (this is Result.Fail) throw AssertionError(error.toString())
    return (this as Result.Ok<T>).data
}

/** The time of reading the books of the catalog, over real databases and a clock the test moves. */
@Suppress("TooManyFunctions") // one test per behaviour
class BookTimeTest {
    private val data = scratchFolder("mind-book-time")
    private var now = START
    private val core: CoreApi = MindCore.open(data.absolutePath, { now }, { 0 })

    init {
        runBlocking { core.dataFolder.start().data() }
    }

    @AfterTest
    fun remove() {
        (core as AutoCloseable).close()
        data.deleteRecursively()
    }

    private suspend fun workspace(): Int {
        val id = core.workspaces.create(WorkspaceCreateInput("Teste")).data().id
        core.openWorkspace(id).data()
        return id
    }

    /** Lets [minutes] go by with the app running. */
    private suspend fun pass(minutes: Int) = repeat(minutes * 2) {
        now += MINUTE / 2
        core.time.tick().data()
    }

    /** Reads for [minutes], turning a page every five of them, with the app ticking as it does. */
    private suspend fun read(minutes: Int, workspaceId: Int? = null) {
        core.time.bookActivity(BookActivityInput(BOOK, workspaceId)).data()
        repeat(minutes * 2) { half ->
            now += MINUTE / 2
            core.time.tick().data()
            if (half % 10 == 9) core.time.bookActivity(BookActivityInput(BOOK, workspaceId)).data()
        }
    }

    private suspend fun state(workspaceId: Int): TimeState = core.time.state(WorkspaceOnlyInput(workspaceId)).data()

    @Test
    fun anHourOfABookReadWithNoWorkspaceOpenShowsInEveryWorkspace() = runBlocking {
        read(60)
        core.time.leaveBook(BOOK).data()
        now += 30 * MINUTE

        val id = workspace()
        assertEquals(3600, state(id).bySource.reading)
        assertEquals(3600, state(id).todaySeconds)
        val stats = core.timeReport.stats(TimeStatsInput(id, 7)).data()
        assertEquals(3600, stats.totalSeconds)
        assertEquals(BOOK, stats.byMaterial.single().bookUid)
        assertEquals(3600, stats.byTopic.single().seconds)
        val sessions = core.timeReport.sessions(TimeSessionsInput(id)).data().sessions
        assertEquals(3600, sessions.sumOf { it.seconds })
    }

    @Test
    fun anIntervalOfABookCanBeDeleted() = runBlocking {
        val id = workspace()
        read(10, id)
        core.time.leaveBook(BOOK).data()
        val session = core.timeReport.sessions(TimeSessionsInput(id)).data().sessions.single()

        core.timeReport.deleteSession(TimeDeleteSessionInput(id, session.id, ofBook = true)).data()

        assertEquals(emptyList(), core.timeReport.sessions(TimeSessionsInput(id)).data().sessions)
        assertEquals(0, state(id).bySource.reading)
    }

    @Test
    fun theDurationOfAnIntervalCanBeCorrected() = runBlocking {
        val id = workspace()
        core.time.activity(TimeActivityInput(id, ActivitySource.CARDS)).data()
        pass(1)
        read(10, id)
        core.time.leaveBook(BOOK).data()
        val (book, cards) = core.timeReport.sessions(TimeSessionsInput(id)).data().sessions

        core.timeReport.editSession(TimeEditSessionInput(id, book.id, 40 * 60, ofBook = true)).data()
        core.timeReport.editSession(TimeEditSessionInput(id, cards.id, 30)).data()

        assertEquals(40 * 60, state(id).bySource.reading)
        assertEquals(30, state(id).bySource.cards)
        val corrected = core.timeReport.sessions(TimeSessionsInput(id)).data().sessions
        assertEquals(listOf(40 * 60, 30), corrected.map { it.seconds })
        assertEquals("2026-03-10T15:41:00.000Z", corrected.first().endedAt)
    }

    @Test
    fun olderIntervalsAreReadAfterTheNewestOnes() = runBlocking {
        val id = workspace()
        repeat(3) {
            core.time.activity(TimeActivityInput(id, ActivitySource.CARDS)).data()
            pass(1)
            read(1, id)
            core.time.leaveBook(BOOK).data()
        }
        val all = core.timeReport.sessions(TimeSessionsInput(id)).data().sessions
        assertEquals(6, all.size)

        val older = core.timeReport.sessions(TimeSessionsInput(id, limit = 3, offset = 2)).data().sessions

        assertEquals(all.subList(2, 5), older)
    }

    @Test
    fun turningFromAMaterialToABookCountsEachMinuteOnce() = runBlocking {
        val id = workspace()
        core.time.activity(TimeActivityInput(id, ActivitySource.CARDS)).data()
        pass(1)
        read(10, id)
        assertEquals(TimeStatus.RUNNING, state(id).status)
        pass(1)
        core.time.activity(TimeActivityInput(id, ActivitySource.CARDS)).data()
        pass(1)
        core.time.pause(WorkspaceOnlyInput(id)).data()

        val seconds = state(id).bySource
        assertEquals(11 * 60, seconds.reading)
        assertEquals(2 * 60, seconds.cards)
    }

    @Test
    fun theScreenShowsTheTimerOfTheBookAndItsButtonsReachIt() = runBlocking {
        val id = workspace()
        read(10, id)
        assertEquals(TimeStatus.RUNNING, state(id).status)
        assertEquals(600, state(id).activeSeconds)

        core.time.stop(WorkspaceOnlyInput(id)).data()

        assertEquals(TimeStatus.IDLE, state(id).status)
        assertEquals(600, state(id).bySource.reading)
    }

    @Test
    fun aBookLeftOpenCountsUpToTheReadingLimitAndOffersTheRest() = runBlocking {
        core.time.bookActivity(BookActivityInput(BOOK)).data()
        pass(25)
        core.time.bookActivity(BookActivityInput(BOOK)).data()
        val back = checkNotNull(core.time.bookState())
        assertEquals(600, back.bySource.reading)
        assertEquals(15 * 60, back.missedSeconds)

        core.time.answerBookMissed(true).data()

        val counted = checkNotNull(core.time.bookState())
        assertEquals(25 * 60, counted.bySource.reading)
        assertNull(counted.missedSeconds)
    }

    @Test
    fun aTimerStartedByHandAbsorbsTheReading() = runBlocking {
        val id = workspace()
        core.time.start(TimeStartInput(id)).data()
        read(10, id)

        assertEquals(0, state(id).bySource.reading)
        assertEquals(600, state(id).bySource.manual)
    }

    @Test
    fun aWorkspaceThatDoesNotCountByItselfDoesNotCountItsBooksEither() = runBlocking {
        val id = workspace()
        core.timeReport.saveSettings(TimeSaveSettingsInput(id, autoEnabled = false)).data()
        read(10, id)

        assertEquals(0, state(id).todaySeconds)
    }
}
