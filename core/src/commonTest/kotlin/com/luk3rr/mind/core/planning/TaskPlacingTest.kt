/*
 * Filename: planning/TaskPlacingTest.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.data
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TaskPlacingTest {
    private val planning = Planning()

    private suspend fun subject(): SubjectView = planning.queueOf("Álgebra").queue.single()

    private fun SubjectView.titles(lane: Int = 0) = lanes[lane].tasks.map { it.title }

    private fun SubjectView.draft(title: String, lane: Int = 0) = TaskDraft(uid, lanes[lane].uid, title)

    private suspend fun SubjectView.fill(vararg titles: String): SubjectView {
        planning.api.addTasks(titles.map { draft(it) }).data()
        return planning.api.load().data().subject(uid)!!
    }

    @Test
    fun aBatchIsAddedInTheOrderGivenAtTheEndOfTheLane() = runTest {
        val subject = subject().let { it.fill("um") }
        val added = planning.api.addTasks(listOf("dois", "três", "quatro").map { subject.draft(it) }).data()
        assertEquals(3, added.uids.size)
        val tasks = added.plan.subject(subject.uid)!!.lanes[0].tasks
        assertEquals(listOf("um", "dois", "três", "quatro"), tasks.map { it.title })
        assertEquals(added.uids, tasks.drop(1).map { it.uid })
    }

    @Test
    fun aBatchGoesToTheStartOrAfterOrBeforeATaskKeepingItsOrder() = runTest {
        val subject = subject().fill("a", "b", "c")
        val (a, b) = subject.lanes[0].tasks
        planning.api.addTasks(listOf("s1", "s2").map { subject.draft(it) }, TaskPlace.Start).data()
        planning.api.addTasks(listOf("x1", "x2").map { subject.draft(it) }, TaskPlace.After(a.uid)).data()
        val last = planning.api.addTasks(listOf("y1", "y2").map { subject.draft(it) }, TaskPlace.Before(b.uid)).data()
        assertEquals(
            listOf("s1", "s2", "a", "x1", "x2", "y1", "y2", "b", "c"),
            last.plan.subject(subject.uid)!!.titles(),
        )
    }

    @Test
    fun aBatchWithOneBadTaskAddsNothing() = runTest {
        val subject = subject()
        val refused = planning.api.addTasks(
            listOf(subject.draft("bom"), subject.draft("ruim").copy(due = "2026-13-45")),
        )
        assertIs<Result.Fail>(refused)
        val unnamed = planning.api.addTasks(listOf(subject.draft("bom"), subject.draft(" ")))
        assertEquals("tasks[1].title", assertIs<Result.Fail>(unnamed).error.fields!!.single().field)
        assertTrue(planning.api.load().data().subject(subject.uid)!!.tasks.isEmpty())
        assertIs<Result.Fail>(planning.api.addTasks(emptyList()))
        assertIs<Result.Fail>(planning.api.addTasks(List(MAX_TASKS_AT_ONCE + 1) { subject.draft("t$it") }))
    }

    @Test
    fun aPlaceBesideATaskOfAnotherLaneIsRefused() = runTest {
        val subject = subject().fill("a")
        val anchor = subject.lanes[0].tasks.single()
        val refused = planning.api.addTasks(listOf(subject.draft("x", lane = 1)), TaskPlace.After(anchor.uid))
        assertEquals(ErrorCode.VALIDATION_ERROR, assertIs<Result.Fail>(refused).error.code)
        assertIs<Result.Fail>(planning.api.addTasks(listOf(subject.draft("x")), TaskPlace.After("nowhere")))
    }

    @Test
    fun aTaskMovesToAnotherLaneAtAPlaceOrWithinItsOwn() = runTest {
        val subject = subject().fill("a", "b", "c")
        planning.api.addTasks(listOf(subject.draft("d", lane = 1), subject.draft("e", lane = 1))).data()
        val tasks = planning.api.load().data().subject(subject.uid)!!.lanes
        val (a, b, c) = tasks[0].tasks
        val doing = tasks[1]
        planning.api.placeTask(a.uid, doing.uid, TaskPlace.After(doing.tasks[0].uid)).data()
        var now = planning.api.load().data().subject(subject.uid)!!
        assertEquals(listOf("b", "c"), now.titles(0))
        assertEquals(listOf("d", "a", "e"), now.titles(1))
        planning.api.placeTask(c.uid, null, TaskPlace.Start).data()
        now = planning.api.load().data().subject(subject.uid)!!
        assertEquals(listOf("c", "b"), now.titles(0))
        assertEquals(
            ErrorCode.VALIDATION_ERROR,
            assertIs<Result.Fail>(planning.api.placeTask(b.uid, null, TaskPlace.After(b.uid))).error.code,
        )
    }

    @Test
    fun reorderingGivesTheListedTasksTheirNewOrderInTheirOwnPlaces() = runTest {
        val subject = subject().fill("a", "b", "c", "d", "e")
        val byTitle = subject.lanes[0].tasks.associate { it.title to it.uid }
        val plan = planning.api.reorderTasks(
            subject.lanes[0].uid,
            listOf("e", "b", "a").map { byTitle.getValue(it) },
        ).data()
        assertEquals(listOf("e", "b", "c", "d", "a"), plan.subject(subject.uid)!!.titles())
        assertIs<Result.Fail>(
            planning.api.reorderTasks(subject.lanes[0].uid, listOf(byTitle.getValue("a"), byTitle.getValue("a"))),
        )
        assertIs<Result.Fail>(planning.api.reorderTasks(subject.lanes[1].uid, listOf(byTitle.getValue("a"))))
    }

    @Test
    fun archivingATaskArchivesItsSubtasksAndRestoringMakesACopyOfThemAll() = runTest {
        val subject = subject()
        val marker = planning.api.addMarker("Teoria").data().markers.last()
        val parent = planning.api.addTasks(
            listOf(
                subject.draft(
                    "pai",
                ).copy(markers = setOf(marker.uid), tags = listOf("t1"), description = "linha 1\nlinha 2"),
            ),
        ).data()
        val parentUid = parent.uids.single()
        planning.api.addTasks(listOf(subject.draft("filha").copy(parentUid = parentUid))).data()
        assertEquals(listOf("pai", "filha"), planning.api.load().data().subject(subject.uid)!!.titles())

        val archived = planning.api.archiveTask(parentUid).data()
        assertTrue(archived.subject(subject.uid)!!.tasks.isEmpty())

        val restored = planning.api.restoreTask(parentUid).data()
        assertNotEquals(parentUid, restored.uid)
        val now = restored.plan.subject(subject.uid)!!
        assertEquals(listOf("pai", "filha"), now.titles())
        val copy = now.tasks.first { it.uid == restored.uid }
        assertEquals(setOf(marker.uid), copy.markers)
        assertEquals(listOf("t1"), copy.tags)
        assertEquals("linha 1\nlinha 2", copy.description)
        assertEquals(restored.uid, now.tasks.single { it.title == "filha" }.parent?.uid)
        assertIs<Result.Fail>(planning.api.restoreTask(restored.uid))
    }

    @Test
    fun aDeletedSubjectComesBackAsACopyWithItsLanesAndTasks() = runTest {
        val subject = subject().fill("a", "b")
        val after = planning.api.deleteSubject(subject.uid).data()
        assertTrue(after.subject(subject.uid) == null || after.queue.isEmpty())
        val restored = planning.api.restoreSubject(subject.uid).data()
        val copy = restored.plan.subject(restored.uid)!!
        assertNotEquals(subject.uid, copy.uid)
        assertEquals("Álgebra", copy.title)
        assertEquals(subject.lanes.map { it.title }, copy.lanes.map { it.title })
        assertEquals(listOf("a", "b"), copy.titles())
        assertEquals(restored.uid, restored.plan.current?.uid)
        assertIs<Result.Fail>(planning.api.restoreSubject(restored.uid))
    }

    @Test
    fun aDryRunAnswersWhatWouldHappenAndKeepsNothing() = runTest {
        val subject = subject().fill("a")
        val dry = withContext(PlanningDryRun()) {
            planning.api.addTasks(listOf(subject.draft("b"), subject.draft("c")))
        }.data()
        assertEquals(listOf("a", "b", "c"), dry.plan.subject(subject.uid)!!.titles())
        assertEquals(listOf("a"), planning.api.load().data().subject(subject.uid)!!.titles())
        val refused = withContext(PlanningDryRun()) { planning.api.addTasks(listOf(subject.draft(" "))) }
        assertIs<Result.Fail>(refused)
    }

    @Test
    fun tasksWithTheSameRankAreNumberedAgainBeforeAPlaceIsFound() = runTest {
        val subject = subject().fill("a", "b", "c")
        val rows = planning.files.rows!!
        planning.files.rows = rows.copy(tasks = rows.tasks.map { it.copy(rank = "m") })
        val first = planning.api.load().data().subject(subject.uid)!!.lanes[0].tasks.first()
        val plan = planning.api.addTasks(listOf(subject.draft("x")), TaskPlace.After(first.uid)).data().plan
        assertEquals(listOf(first.title, "x"), plan.subject(subject.uid)!!.titles().take(2))
        assertEquals(4, plan.subject(subject.uid)!!.titles().size)
    }
}
