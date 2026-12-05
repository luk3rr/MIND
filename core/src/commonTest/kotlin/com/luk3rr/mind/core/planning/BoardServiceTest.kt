/*
 * Filename: planning/BoardServiceTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.NoPlanning
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.data
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private fun PlanView.board() = queue[0].lanes

private fun PlanView.laneTitles() = board().map { it.title }

private fun PlanView.taskTitles() = board().map { lane -> lane.tasks.map { it.title } }

private fun refused(result: Result<*>) = assertIs<Result.Fail>(result).error.message

@Suppress("TooManyFunctions") // one test per behaviour
class BoardServiceTest {
    private suspend fun Planning.subject(): PlanView = queueOf("A")

    private suspend fun Planning.task(plan: PlanView, title: String, lane: Int = 0): PlanView =
        api.createTask(TaskDraft(plan.queue[0].uid, plan.board()[lane].uid, title)).data()

    @Test
    fun aSubjectStartsWithThreeLanesOfTheThreeStates() = runTest {
        val plan = Planning().subject()

        assertEquals(listOf("A fazer", "Fazendo", "Feito"), plan.laneTitles())
        assertEquals(listOf(LaneState.TODO, LaneState.DOING, LaneState.DONE), plan.board().map { it.state })
    }

    @Test
    fun lanesAreAddedRenamedMovedAndChangeState() = runTest {
        val planning = Planning()
        var plan = planning.subject()

        plan = planning.api.addLane(plan.queue[0].uid, " Revisando ", LaneState.TODO).data()
        val added = plan.board()[3].uid
        plan = planning.api.setLaneState(added, LaneState.DOING).data()
        plan = planning.api.renameLane(added, "Revisão").data()
        plan = planning.api.moveLane(added, up = true).data()

        assertEquals(listOf("A fazer", "Fazendo", "Revisão", "Feito"), plan.laneTitles())
        assertEquals(LaneState.DOING, plan.board()[2].state)
        assertEquals("Dê um nome à raia.", refused(planning.api.renameLane(added, "  ")))
        assertEquals("Esta raia não existe mais.", refused(planning.api.renameLane("nada", "B")))
    }

    @Test
    fun deletingALaneSendsItsTasksToTheChosenOneAndTheLastLaneStays() = runTest {
        val planning = Planning()
        var plan = planning.task(planning.subject(), "um")
        plan = planning.task(plan, "dois", lane = 1)
        val (todo, doing, done) = plan.board().map { it.uid }

        assertEquals("Escolha para qual raia vão as tarefas.", refused(planning.api.deleteLane(todo, null)))
        assertEquals("Escolha para qual raia vão as tarefas.", refused(planning.api.deleteLane(todo, todo)))
        plan = planning.api.deleteLane(todo, doing).data()
        assertEquals(listOf(listOf("dois", "um"), emptyList()), plan.taskTitles())

        plan = planning.api.deleteLane(done, null).data()
        assertEquals("O assunto precisa de ao menos uma raia.", refused(planning.api.deleteLane(doing, null)))
        assertEquals(listOf("Fazendo"), plan.laneTitles())
    }

    @Test
    fun tasksAreCreatedEditedMovedAndDeleted() = runTest {
        val planning = Planning()
        var plan = planning.task(planning.subject(), " um ")
        plan = planning.task(plan, "dois")
        val subject = plan.queue[0].uid
        val (todo, doing) = plan.board().map { it.uid }
        val first = plan.board()[0].tasks[0].uid

        plan = planning.api.editTask(first, TaskDraft(subject, todo, "um!")).data()
        assertEquals(listOf("um!", "dois"), plan.taskTitles()[0])
        plan = planning.api.moveTask(first, doing).data()
        plan = planning.api.moveTask(first, doing).data()
        assertEquals(listOf(listOf("dois"), listOf("um!"), emptyList()), plan.taskTitles())
        plan = planning.api.deleteTask(first).data()

        assertEquals(1, plan.queue[0].tasks.size)
        assertEquals("Esta tarefa não existe mais.", refused(planning.api.moveTask(first, todo)))
        assertEquals("Dê um nome à tarefa.", refused(planning.api.createTask(TaskDraft(subject, todo, " "))))
    }

    @Test
    fun aTaskCanBeTakenToAnotherSubject() = runTest {
        val planning = Planning()
        var plan = planning.queueOf("A", "B")
        plan = planning.task(plan, "um")
        val task = plan.board()[0].tasks[0].uid
        val other = plan.queue[1]
        val wrongLane = TaskDraft(other.uid, plan.board()[0].uid, "um")

        assertEquals(
            ErrorCode.VALIDATION_ERROR,
            assertIs<Result.Fail>(planning.api.editTask(task, wrongLane)).error.code,
        )
        plan = planning.api.editTask(task, TaskDraft(other.uid, other.lanes[2].uid, "um")).data()

        assertEquals(0, plan.queue[0].tasks.size)
        assertEquals(listOf("um"), plan.queue[1].lanes[2].tasks.map { it.title })
    }

    @Test
    fun whatTwoDevicesDeletedIsResolvedWhenRead() = runTest {
        val planning = Planning()
        planning.task(planning.subject(), "um", lane = 1)
        val rows = checkNotNull(planning.files.rows)

        // Another device deleted the lane of the task, without having seen the task.
        planning.files.rows = rows.copy(lanes = rows.lanes.map { it.copy(deleted = it.title == "Fazendo") })
        assertEquals(listOf(listOf("um"), emptyList()), planning.api.load().data().taskTitles())

        // And between them every lane went away: the first one stays.
        planning.files.rows = rows.copy(lanes = rows.lanes.map { it.copy(deleted = true) })
        val plan = planning.api.load().data()
        assertEquals(listOf("A fazer"), plan.laneTitles())
        assertEquals(listOf(listOf("um")), plan.taskTitles())
    }

    @Test
    fun aPlanningThatIsNotThereRefusesTheBoard() = runTest {
        val draft = TaskDraft("s", "l", "t")
        listOf(
            NoPlanning.addLane("s", "t", LaneState.TODO),
            NoPlanning.renameLane("l", "t"),
            NoPlanning.setLaneState("l", LaneState.DONE),
            NoPlanning.moveLane("l", up = true),
            NoPlanning.deleteLane("l", null),
            NoPlanning.createTask(draft),
            NoPlanning.editTask("t", draft),
            NoPlanning.moveTask("t", "l"),
            NoPlanning.deleteTask("t"),
        ).forEach { assertEquals(ErrorCode.OPEN_FAILED, assertIs<Result.Fail>(it).error.code) }
    }
}
