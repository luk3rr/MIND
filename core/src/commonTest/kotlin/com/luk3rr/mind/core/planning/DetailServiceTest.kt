/*
 * Filename: planning/DetailServiceTest.kt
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
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val DAY_MS = 86_400_000L

private fun PlanView.task(title: String) = queue.flatMap { it.tasks }.first { it.title == title }

private fun refused(result: Result<*>) = assertIs<Result.Fail>(result).error.message

/** A subject whose tasks are made and edited by title. */
private class Tasks(val planning: Planning, var plan: PlanView) {
    val subject get() = plan.queue[0]

    fun draft(title: String, lane: Int = 0) = TaskDraft(subject.uid, subject.lanes[lane].uid, title)

    suspend fun add(title: String, lane: Int = 0, change: TaskDraft.() -> TaskDraft = { this }): TaskView {
        plan = planning.api.createTask(draft(title, lane).change()).data()
        return plan.task(title)
    }

    suspend fun edit(task: TaskView, change: TaskDraft.() -> TaskDraft): TaskView {
        val lane = subject.lanes.indexOfFirst { it.uid == task.laneUid }
        plan = planning.api.editTask(task.uid, draft(task.title, lane).change()).data()
        return plan.task(task.title)
    }

    suspend fun tryAdd(change: TaskDraft.() -> TaskDraft) = planning.api.createTask(draft("x").change())
}

private suspend fun tasks(): Tasks = Planning().let { Tasks(it, it.queueOf("A")) }

@Suppress("TooManyFunctions") // one test per behaviour
class DetailServiceTest {
    @Test
    fun aTaskKeepsWhatIsWrittenOnIt() = runTest {
        val tasks = tasks()

        val task = tasks.add("um") {
            copy(
                markers = setOf("marker-theory", "nenhum"),
                stoppedAt = " parei aqui\nna metade ",
                review = "a condição",
                tags = listOf(" #Prova ", "prova", "base", " "),
                due = " 5/12/2026 ",
            )
        }

        assertEquals(listOf("Teoria", "Questões"), tasks.plan.markers.map { it.title })
        assertEquals(setOf("marker-theory"), task.markers)
        assertEquals("parei aqui\nna metade", task.stoppedAt)
        assertTrue(task.reviewPending)
        assertEquals(listOf("base", "prova"), task.tags)
        assertEquals("2026-12-05", task.due?.date)

        val edited = tasks.edit(task) { copy(markers = setOf("marker-questions"), tags = listOf("Base")) }
        assertEquals(setOf("marker-questions"), edited.markers)
        assertEquals(listOf("Base"), edited.tags)
        assertEquals("", edited.stoppedAt)
        assertNull(edited.due)
        assertFalse(edited.reviewPending)
    }

    @Test
    fun savingATaskWithoutChangingItWritesNothing() = runTest {
        val tasks = tasks()
        val task = tasks.add("um") { copy(markers = setOf("marker-theory"), tags = listOf("base"), due = "1/1/2030") }
        val before = tasks.planning.files.rows

        tasks.edit(task) { copy(markers = setOf("marker-theory"), tags = listOf("base"), due = "01/01/2030") }

        assertEquals(before, tasks.planning.files.rows)
    }

    @Test
    fun aDateThatIsNotInTheCalendarOrATagTooLongIsRefused() = runTest {
        val tasks = tasks()

        listOf("31/02/2027", "2027-02-01", "amanhã", "1/13/2027").forEach { due ->
            assertEquals("Escreva o prazo como dd/mm/aaaa.", refused(tasks.tryAdd { copy(due = due) }), due)
        }
        assertEquals("Use até 40 caracteres em uma tag.", refused(tasks.tryAdd { copy(tags = listOf("a".repeat(41))) }))
        assertEquals("29/02/2028", DueDates.written(checkNotNull(DueDates.read("29/2/2028"))))
    }

    @Test
    fun aDueDateIsOverdueAfterItsStudyDayUnlessTheTaskIsDone() = runTest {
        val tasks = tasks()
        val today = DueDates.written(
            com.luk3rr.mind.core.clock.StudyDay.of(tasks.planning.now, com.luk3rr.mind.core.clock.UTC),
        )
        tasks.add("um") { copy(due = today) }
        tasks.add("feita", lane = 2) { copy(due = today) }
        assertEquals(false, tasks.plan.task("um").due?.overdue)

        tasks.planning.now += DAY_MS
        tasks.plan = tasks.planning.api.load().data()

        assertEquals(true, tasks.plan.task("um").due?.overdue)
        assertEquals(false, tasks.plan.task("feita").due?.overdue)
    }

    @Test
    fun aParentHasOneLevelAndCountsItsDoneChildren() = runTest {
        val tasks = tasks()
        val parent = tasks.add("pai")
        val child = tasks.add("a") { copy(parentUid = parent.uid) }
        tasks.add("b", lane = 2) { copy(parentUid = parent.uid) }
        val other = tasks.add("outra")

        assertEquals(TaskRef(parent.uid, "pai"), tasks.plan.task("a").parent)
        assertEquals(2 to 1, tasks.plan.task("pai").let { it.children to it.childrenDone })
        assertFalse(tasks.subject.mayBeParent(child, other.uid))
        assertFalse(tasks.subject.mayBeParent(other, parent.uid))
        assertTrue(tasks.subject.mayBeParent(parent, other.uid))
        val message = "Esta tarefa não pode ser a pai: há um só nível."
        assertEquals(message, refused(tasks.tryAdd { copy(parentUid = child.uid) }))
        val underOther = tasks.draft("pai").copy(parentUid = other.uid)
        assertEquals(message, refused(tasks.planning.api.editTask(parent.uid, underOther)))

        tasks.plan = tasks.planning.api.deleteTask(parent.uid).data()
        assertNull(tasks.plan.task("a").parent)
    }

    @Test
    fun parentsTwoDevicesTangledAreResolvedWhenRead() = runTest {
        val tasks = tasks()
        val first = tasks.add("um")
        val second = tasks.add("dois") { copy(parentUid = first.uid) }
        val files = tasks.planning.files
        val rows = checkNotNull(files.rows)

        // Another device made the first the child of the second, without having seen the opposite.
        files.rows = rows.copy(
            tasks = rows.tasks.map {
                if (it.uid == first.uid) it.copy(notes = it.notes.copy(parentUid = second.uid)) else it
            },
        )

        val plan = tasks.planning.api.load().data()
        assertTrue(plan.queue[0].tasks.all { it.parent == null && it.children == 0 })
    }

    @Test
    fun aReviewIsMarkedAsDoneAndTakenBack() = runTest {
        val tasks = tasks()
        val task = tasks.add("um") { copy(review = "a condição") }

        val reviewed = tasks.planning.api.markReviewed(task.uid).data()

        assertFalse(reviewed.plan.task("um").reviewPending)
        assertEquals("Esta tarefa não tem revisão pendente.", refused(tasks.planning.api.markReviewed(task.uid)))
        assertEquals("a condição", tasks.planning.api.undoReview(reviewed.undo).data().task("um").review)
        assertEquals("A tarefa já tem outra revisão anotada.", refused(tasks.planning.api.undoReview(reviewed.undo)))
    }

    @Test
    fun markersAreForTheWholePlanning() = runTest {
        val tasks = tasks()
        val task = tasks.add("um") { copy(markers = setOf("marker-theory")) }

        var plan = tasks.planning.api.addMarker("Resumo").data()
        val added = plan.markers.last().uid
        plan = tasks.planning.api.moveMarker(added, up = true).data()
        plan = tasks.planning.api.renameMarker(added, "Resumos").data()
        assertEquals(listOf("Teoria", "Resumos", "Questões"), plan.markers.map { it.title })

        plan = tasks.planning.api.deleteMarker("marker-theory").data()
        assertEquals(emptySet(), plan.task(task.title).markers)
        assertEquals("Este marcador não existe mais.", refused(tasks.planning.api.deleteMarker("marker-theory")))
        assertEquals("Dê um nome ao marcador.", refused(tasks.planning.api.addMarker(" ")))
    }

    @Test
    fun aPlanningThatIsNotThereRefusesTheDetails() = runTest {
        listOf(
            NoPlanning.addMarker("t"),
            NoPlanning.renameMarker("m", "t"),
            NoPlanning.moveMarker("m", up = true),
            NoPlanning.deleteMarker("m"),
            NoPlanning.markReviewed("t"),
            NoPlanning.undoReview(ReviewUndo("t", "t", "n")),
        ).forEach { assertEquals(ErrorCode.OPEN_FAILED, assertIs<Result.Fail>(it).error.code) }
    }
}
