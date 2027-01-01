/*
 * Filename: planning/TaskHistoryTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.data
import com.luk3rr.mind.core.mcp.McpServer
import com.luk3rr.mind.core.mcp.McpToolbox
import com.luk3rr.mind.core.mcp.clientName
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun Planning.kinds() = files.events.map { it.kind }

private suspend fun Planning.board(): List<LaneView> = api.load().data().queue[0].lanes

private suspend fun Planning.card(title: String = "um"): String {
    val plan = queueOf("A")
    val lane = plan.queue[0].lanes[0]
    return api.createTask(TaskDraft(plan.queue[0].uid, lane.uid, title)).data().queue[0].lanes[0].tasks.last().uid
}

class TaskHistoryTest {
    @Test
    fun creatingAndMovingSayWhereTheCardWasAndWent() = runTest {
        val planning = Planning()
        val task = planning.card()
        val (todo, _, done) = planning.board()

        planning.api.moveTask(task, done.uid).data()

        val (created, moved) = planning.files.events
        assertEquals(TaskEventKind.CREATED to todo.uid, created.kind to created.to?.laneUid)
        assertNull(created.from)
        assertEquals(TaskEventKind.MOVED, moved.kind)
        assertEquals("A fazer" to "Feito", moved.from?.lane to moved.to?.lane)
        assertEquals(LaneState.DONE, moved.to?.state)
        assertEquals(ChangeOrigin.MANUAL, moved.origin)
        assertEquals(task, moved.taskUid)
    }

    @Test
    fun anEditSaysWhichFieldsChangedAndNothingChangedIsNoEvent() = runTest {
        val planning = Planning()
        val task = planning.card()
        val (todo, doing) = planning.board()
        val subject = planning.api.load().data().queue[0].uid
        val same = TaskDraft(subject, todo.uid, "um")

        planning.api.editTask(task, same).data()
        assertEquals(listOf(TaskEventKind.CREATED), planning.kinds())

        planning.api.editTask(task, same.copy(title = "dois", description = "x", tags = listOf("a"))).data()
        planning.api.editTask(
            task,
            TaskDraft(subject, doing.uid, "dois", description = "x", tags = listOf("a"), due = "2027-02-01"),
        ).data()

        val (first, moved, second) = planning.files.events.drop(1)
        assertEquals(setOf(EditedField.TITLE, EditedField.DESCRIPTION, EditedField.TAGS), first.fields)
        assertEquals(TaskEventKind.MOVED, moved.kind)
        assertEquals(setOf(EditedField.DUE), second.fields)
    }

    @Test
    fun reorderingRenamingALaneAndADryRunLeaveNoHistory() = runTest {
        val planning = Planning()
        val first = planning.card()
        val todo = planning.board()[0]
        val subject = planning.api.load().data().queue[0].uid
        val second = planning.api.createTask(TaskDraft(subject, todo.uid, "dois")).data()
            .queue[0].lanes[0].tasks.last().uid
        val before = planning.files.events

        planning.api.reorderTasks(todo.uid, listOf(second, first)).data()
        planning.api.renameLane(todo.uid, "Fila").data()
        withContext(PlanningDryRun()) { planning.api.archiveTask(first).data() }

        assertEquals(before, planning.files.events)
    }

    @Test
    fun deletingALaneMovesItsCards() = runTest {
        val planning = Planning()
        planning.card()
        val (todo, doing) = planning.board()

        planning.api.deleteLane(todo.uid, doing.uid).data()

        val moved = planning.files.events.last()
        assertEquals(TaskEventKind.MOVED, moved.kind)
        assertEquals(todo.uid to doing.uid, moved.from?.laneUid to moved.to?.laneUid)
    }

    @Test
    fun aRestoredCopyPointsToTheCardItCameFrom() = runTest {
        val planning = Planning()
        val task = planning.card()
        planning.api.archiveTask(task).data()

        val copy = planning.api.restoreTask(task).data().uid

        assertEquals(listOf(TaskEventKind.CREATED, TaskEventKind.ARCHIVED, TaskEventKind.RESTORED), planning.kinds())
        assertEquals(copy to task, planning.files.events.last().let { it.taskUid to it.previousUid })
    }

    @Test
    fun archivingAndRestoringASubjectIsToldOnItsCards() = runTest {
        val planning = Planning()
        val task = planning.card()
        val subject = planning.api.load().data().queue[0].uid

        planning.api.deleteSubject(subject).data()
        planning.api.restoreSubject(subject).data()

        assertEquals(listOf(TaskEventKind.CREATED, TaskEventKind.ARCHIVED, TaskEventKind.RESTORED), planning.kinds())
        assertEquals(task, planning.files.events.last().previousUid)
    }

    @Test
    fun whatAnAiClientChangesIsMarkedWithItsName() = runTest {
        val planning = Planning()
        val task = planning.card()
        val done = planning.board()[2]
        val server = McpServer(McpToolbox(planning.core), "1.0.0", { false }, nowMs = { planning.now })

        server.handle(
            """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"move_plan_task",""" +
                """"arguments":{"taskUid":"$task","lane":"${done.title}"}}}""",
            "claude-code/2.0 (cli)",
        )

        val moved = planning.files.events.last()
        assertEquals(ChangeOrigin.MCP to "claude-code", moved.origin to moved.client)
    }

    @Test
    fun theClientNameIsOnlyTheProductOfTheUserAgent() {
        assertEquals("claude-code", clientName("claude-code/2.0 (cli)"))
        assertEquals("curl", clientName(" curl "))
        assertNull(clientName("()"))
        assertNull(clientName(null))
    }
}
