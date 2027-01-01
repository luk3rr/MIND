/*
 * Filename: planning/CardTimelineTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.data
import com.luk3rr.mind.core.fsrs.Iso
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val HOUR = 3_600L

private fun Planning.later(hours: Long) {
    now += hours * HOUR * 1_000
}

private class Board(val planning: Planning, val subject: String, val lanes: List<String>) {
    val todo = lanes[0]
    val doing = lanes[1]
    val done = lanes[2]

    suspend fun card(): String = planning.api.createTask(TaskDraft(subject, todo, "um")).data()
        .queue[0].lanes[0].tasks.last().uid

    suspend fun history(uid: String, from: String? = null, to: String? = null) =
        planning.api.cardHistories(from, to).data().first { it.uid == uid }
}

private suspend fun board(): Board {
    val planning = Planning()
    val subject = planning.queueOf("A").queue[0]
    return Board(planning, subject.uid, subject.lanes.map { it.uid })
}

private fun CardHistory.seconds() = times.associate { it.lane to it.seconds }

class CardTimelineTest {
    @Test
    fun timeAddsUpPerLaneAndRunsInTheCurrentOne() = runTest {
        val board = board()
        val planning = board.planning
        val card = board.card()
        planning.later(2)
        planning.api.moveTask(card, board.doing).data()
        planning.later(3)
        planning.api.moveTask(card, board.todo).data()
        planning.later(1)
        planning.api.moveTask(card, board.doing).data()
        planning.later(4)

        val history = board.history(card)

        assertEquals(mapOf("A fazer" to 3 * HOUR, "Fazendo" to 7 * HOUR), history.seconds())
        assertEquals(listOf("Fazendo"), history.times.filter { it.current }.map { it.lane })
        assertTrue(history.fromStart)
        assertNull(history.completedAt)
        assertNull(history.leadSeconds)
    }

    @Test
    fun completionAndLeadTimeAreThoseOfTheLastTimeItGotDone() = runTest {
        val board = board()
        val planning = board.planning
        val card = board.card()
        planning.later(1)
        planning.api.moveTask(card, board.done).data()
        planning.later(1)
        planning.api.moveTask(card, board.doing).data()
        assertNull(board.history(card).completedAt)
        planning.later(1)
        planning.api.moveTask(card, board.done).data()
        val finished = Iso.format(planning.now)
        planning.later(5)

        val history = board.history(card)

        assertEquals(finished, history.completedAt)
        assertEquals(3 * HOUR, history.leadSeconds)
    }

    @Test
    fun aCardFromBeforeTheHistoryHasNoTimeItCannotKnow() = runTest {
        val board = board()
        val planning = board.planning
        val card = board.card()
        planning.files.events = emptyList()
        planning.later(10)

        val untouched = board.history(card)
        assertFalse(untouched.fromStart)
        assertEquals(emptyList(), untouched.times)

        planning.api.moveTask(card, board.doing).data()
        planning.later(2)

        assertEquals(mapOf("Fazendo" to 2 * HOUR), board.history(card).seconds())
    }

    @Test
    fun theArchivedTimeDoesNotCountAndARestoredCardKeepsItsPast() = runTest {
        val board = board()
        val planning = board.planning
        val card = board.card()
        planning.later(1)
        planning.api.archiveTask(card).data()
        planning.later(100)
        val copy = planning.api.restoreTask(card).data().uid
        planning.later(2)

        val history = board.history(copy)

        assertEquals(mapOf("A fazer" to 3 * HOUR), history.seconds())
        assertEquals(3, history.events.size)
        assertTrue(board.history(card).superseded)
        assertTrue(board.history(card).archived)
    }

    @Test
    fun onlyTheTimeInsideThePeriodCounts() = runTest {
        val board = board()
        val planning = board.planning
        val card = board.card()
        val start = planning.now
        planning.later(10)

        val history = board.history(card, Iso.format(start + 2 * HOUR * 1_000), Iso.format(start + 5 * HOUR * 1_000))

        assertEquals(mapOf("A fazer" to 3 * HOUR), history.seconds())
    }
}
