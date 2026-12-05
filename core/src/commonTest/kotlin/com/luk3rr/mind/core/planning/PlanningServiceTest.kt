/*
 * Filename: planning/PlanningServiceTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.NoPlanning
import com.luk3rr.mind.core.PlanningApi
import com.luk3rr.mind.core.TEST_NOW
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.data
import com.luk3rr.mind.core.store.KnownMigrations
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private const val HOUR_MS = 3_600_000L
private const val DAY_MS = 24 * HOUR_MS

internal class Planning {
    val files = MemoryPlanning()
    var now = TEST_NOW
    private var next = 0

    val core = DefaultCoreApi(
        files,
        "/data",
        KnownMigrations(listOf("a0"), emptyList(), listOf(PLANNING_MIGRATION)),
        ids = IdSource { "id-${next++}" },
    ) { now }
    val api: PlanningApi = core.planning

    suspend fun queueOf(vararg titles: String): PlanView {
        var plan = api.load().data()
        titles.forEach { plan = api.createSubject(it).data() }
        return plan
    }
}

private fun PlanView.titles() = queue.map { it.title }

private fun failure(result: Result<*>) = assertIs<Result.Fail>(result).error

class PlanningServiceTest {
    @Test
    fun lookingAtAnEmptyPlanningMakesNoDatabase() = runTest {
        val planning = Planning()

        val plan = planning.api.load().data()

        assertEquals(PlanView(emptyList(), writable = true, today = "2026-03-10"), plan)
        assertNull(planning.files.rows)
        assertNull(plan.current)
        assertNull(plan.next)
    }

    @Test
    fun subjectsJoinTheEndOfTheQueueWithThreeLanesAndTheFirstIsTheCurrent() = runTest {
        val planning = Planning()

        val plan = planning.queueOf("  Álgebra ", "Biologia", "História")

        assertEquals(listOf("Álgebra", "Biologia", "História"), plan.titles())
        assertEquals("Álgebra", plan.current?.title)
        assertEquals("Biologia", plan.next?.title)
        assertEquals(
            listOf("A fazer" to LaneState.TODO, "Fazendo" to LaneState.DOING, "Feito" to LaneState.DONE),
            planning.files.lanes.filter { it.subjectUid == plan.queue[1].uid }.sortedBy { it.rank }
                .map { it.title to it.state },
        )
    }

    @Test
    fun aSubjectNeedsAShortName() = runTest {
        val planning = Planning()

        assertEquals(ErrorCode.VALIDATION_ERROR, failure(planning.api.createSubject("   ")).code)
        assertEquals("title", failure(planning.api.createSubject("x".repeat(121))).fields?.single()?.field)
        assertNull(planning.files.rows)
    }

    @Test
    fun advancingMarksTheSubjectLeftAsSeenAndGoesAroundTheQueue() = runTest {
        val planning = Planning()
        planning.queueOf("A", "B")

        val first = planning.api.advance().data()
        assertEquals("B", first.plan.current?.title)
        assertEquals(listOf(0, null), first.plan.queue.map { it.daysSinceSeen })
        assertEquals("A", first.undo.title)

        planning.now += 3 * DAY_MS
        val second = planning.api.advance().data()
        assertEquals("A", second.plan.current?.title)
        assertEquals(listOf(3, 0), second.plan.queue.map { it.daysSinceSeen })
    }

    @Test
    fun undoingAnAdvanceBringsBackTheCurrentAndTheDateItHad() = runTest {
        val planning = Planning()
        planning.queueOf("A", "B")
        planning.api.advance()
        planning.api.advance()
        planning.now += 2 * DAY_MS
        val advanced = planning.api.advance().data()

        val back = planning.api.undoAdvance(advanced.undo).data()

        assertEquals("A", back.current?.title)
        assertEquals(listOf(2, 2), back.queue.map { it.daysSinceSeen })
    }

    @Test
    fun anAdvanceInAQueueOfOneCountsTheSubjectAsSeen() = runTest {
        val planning = Planning()
        planning.queueOf("A")

        val advanced = planning.api.advance().data()

        assertEquals("A", advanced.plan.current?.title)
        assertEquals(0, advanced.plan.current?.daysSinceSeen)
        assertNull(advanced.plan.next)
    }

    @Test
    fun theDayTurnsOverAtFourInTheMorning() = runTest {
        val planning = Planning()
        planning.queueOf("A", "B")
        // TEST_NOW is 15:00 UTC: 12 hours later is still the same study day, 14 hours later is the next.
        planning.api.advance()
        planning.now = TEST_NOW + 12 * HOUR_MS
        assertEquals(0, planning.api.load().data().queue[0].daysSinceSeen)
        planning.now = TEST_NOW + 14 * HOUR_MS
        assertEquals(1, planning.api.load().data().queue[0].daysSinceSeen)
    }

    @Test
    fun anySubjectCanBeMadeTheCurrentWithoutBeingSeen() = runTest {
        val planning = Planning()
        val plan = planning.queueOf("A", "B", "C")

        val chosen = planning.api.makeCurrent(plan.queue[2].uid).data()

        assertEquals("C", chosen.current?.title)
        assertEquals(listOf(null, null, null), chosen.queue.map { it.daysSinceSeen })
        assertEquals(ErrorCode.VALIDATION_ERROR, failure(planning.api.makeCurrent("nobody")).code)
    }

    @Test
    fun whenTheCurrentLeftTheQueueTheNextAfterItsPlaceIsTheCurrent() = runTest {
        val planning = Planning()
        val plan = planning.queueOf("A", "B", "C")
        planning.api.makeCurrent(plan.queue[1].uid)
        fun finish(title: String) {
            val rows = checkNotNull(planning.files.rows)
            planning.files.rows =
                rows.copy(subjects = rows.subjects.map { if (it.title == title) it.copy(completedAt = "x") else it })
        }

        finish("B")
        assertEquals("C", planning.api.load().data().current?.title)
        finish("C")
        assertEquals("A", planning.api.load().data().current?.title)
        finish("A")
        assertNull(planning.api.load().data().current)
        assertEquals("A fila não tem assuntos.", failure(planning.api.advance()).message)
    }

    @Test
    fun nothingChangesWhileAnotherAppHoldsTheFolderOrItIsNotClaimed() = runTest {
        val planning = Planning()
        planning.queueOf("A")

        planning.files.lock = """{"app":"other","pid":1,"startedAt":"x"}"""
        val plan = planning.api.load().data()
        assertEquals(false, plan.writable)
        assertEquals(listOf("A"), plan.titles())
        assertEquals(ErrorCode.VALIDATION_ERROR, failure(planning.api.createSubject("B")).code)
        assertEquals(ErrorCode.VALIDATION_ERROR, failure(planning.api.advance()).code)

        planning.files.lock = null
        planning.files.memory.marker = null
        assertEquals(false, planning.api.load().data().writable)
    }

    @Test
    fun aWriteThatFailsLeavesThePlanningAsItWas() = runTest {
        val planning = Planning()
        planning.queueOf("A")
        planning.files.failWrites = true

        val failed = failure(planning.api.createSubject("B"))

        assertEquals(ErrorCode.OPEN_FAILED, failed.code)
        assertEquals("Não foi possível gravar o planejamento: the disk is full", failed.message)
        planning.files.failWrites = false
        assertEquals(listOf("A"), planning.api.load().data().titles())
    }

    @Test
    fun aPlanningOfANewerVersionIsRefusedAndAnOlderOneIsUpdatedOnlyToWrite() = runTest {
        val planning = Planning()
        planning.queueOf("A")
        planning.core.close()
        assertEquals(0, planning.files.openStores)

        planning.files.applied = listOf(PLANNING_MIGRATION, "p9")
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, failure(planning.api.load()).code)
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, failure(planning.api.advance()).code)

        planning.files.applied = emptyList()
        planning.files.memory.marker = null
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, failure(planning.api.load()).code)
        assertEquals(0, planning.files.migrated)
        planning.files.memory.marker = "mind-kmp-data v1\n"
        assertEquals(listOf("A"), planning.api.load().data().titles())
        assertEquals(1, planning.files.migrated)
    }

    @Test
    fun aConcludedSubjectLeavesTheQueueAndCanComeBackToItsPlace() = runTest {
        val planning = Planning()
        val plan = planning.queueOf("A", "B", "C")

        val concluded = planning.api.completeSubject(plan.queue[0].uid).data()
        assertEquals(listOf("B", "C"), concluded.titles())
        assertEquals("B", concluded.current?.title)
        assertEquals(listOf("A"), concluded.concluded.map { it.title })
        assertEquals(ErrorCode.VALIDATION_ERROR, failure(planning.api.completeSubject(plan.queue[0].uid)).code)

        val back = planning.api.returnSubject(plan.queue[0].uid).data()
        assertEquals(listOf("A", "B", "C"), back.titles())
        assertEquals("B", back.current?.title)
    }

    @Test
    fun aQueueThatRanOutStartsAgainWithTheSubjectThatComesBack() = runTest {
        val planning = Planning()
        val plan = planning.queueOf("A", "B")
        plan.queue.forEach { planning.api.completeSubject(it.uid) }
        assertNull(planning.api.load().data().current)

        val back = planning.api.returnSubject(plan.queue[0].uid).data()

        assertEquals("A", back.current?.title)
    }

    @Test
    fun deletingTheCurrentSubjectMovesOnToTheNext() = runTest {
        val planning = Planning()
        val plan = planning.queueOf("A", "B", "C")
        planning.api.makeCurrent(plan.queue[2].uid)

        val left = planning.api.deleteSubject(plan.queue[2].uid).data()

        assertEquals(listOf("A", "B"), left.titles())
        assertEquals("A", left.current?.title)
        assertNull(left.subject(plan.queue[2].uid))
        assertEquals("Este assunto não existe mais.", failure(planning.api.deleteSubject(plan.queue[2].uid)).message)
    }

    @Test
    fun aSubjectCanBeRenamed() = runTest {
        val planning = Planning()
        val uid = planning.queueOf("A").queue[0].uid

        assertEquals(listOf("Z"), planning.api.renameSubject(uid, " Z ").data().titles())
        assertEquals(ErrorCode.VALIDATION_ERROR, failure(planning.api.renameSubject(uid, " ")).code)
        assertEquals(ErrorCode.VALIDATION_ERROR, failure(planning.api.renameSubject("nobody", "Z")).code)
    }

    @Test
    fun movingASubjectKeepsTheCurrentOne() = runTest {
        val planning = Planning()
        val plan = planning.queueOf("A", "B", "C")
        val (a, b, c) = plan.queue.map { it.uid }

        assertEquals(listOf("A", "C", "B"), planning.api.moveSubject(c, up = true).data().titles())
        assertEquals(listOf("C", "A", "B"), planning.api.moveSubject(c, up = true).data().titles())
        assertEquals(listOf("C", "A", "B"), planning.api.moveSubject(c, up = true).data().titles())
        val moved = planning.api.moveSubject(a, up = false).data()
        assertEquals(listOf("C", "B", "A"), moved.titles())
        assertEquals("A", moved.current?.title)
        assertEquals(listOf("C", "A", "B"), planning.api.moveSubject(b, up = false).data().titles())
    }

    @Test
    fun subjectsThatShareAPlaceCanStillBeMoved() = runTest {
        val planning = Planning()
        planning.queueOf("A", "B", "C")
        val rows = checkNotNull(planning.files.rows)
        // Two devices put their subjects in the same place; the identifier orders them.
        planning.files.rows = rows.copy(subjects = rows.subjects.map { it.copy(rank = "n") })
        val last = planning.api.load().data().queue[2]

        val moved = planning.api.moveSubject(last.uid, up = true).data()

        assertEquals(listOf("A", "C", "B"), moved.titles())
        assertEquals(3, checkNotNull(planning.files.rows).subjects.map { it.rank }.distinct().size)
    }

    @Test
    fun aSubjectLeadsToAWorkspaceByItsIdentityAcrossDevices() = runTest {
        val planning = Planning()
        val uid = planning.queueOf("A").queue[0].uid

        val linked = planning.api.linkWorkspace(uid, 1).data()

        assertEquals(LinkedWorkspace(1, "One"), linked.queue[0].workspace)
        val identity = planning.files.memory.workspace.settings.getValue("sync.workspace_id")
        assertEquals(identity, checkNotNull(planning.files.rows).subjects[0].workspaceUid)
        planning.api.linkWorkspace(uid, 1)
        assertEquals(identity, planning.files.memory.workspace.settings.getValue("sync.workspace_id"))

        planning.files.memory.app.rows.clear()
        assertNull(planning.api.load().data().queue[0].workspace)
        assertEquals(ErrorCode.WORKSPACE_NOT_FOUND, failure(planning.api.linkWorkspace(uid, 1)).code)
        assertNull(planning.api.linkWorkspace(uid, null).data().queue[0].workspace)
        assertNull(checkNotNull(planning.files.rows).subjects[0].workspaceUid)
    }

    @Test
    fun theFoldedBandIsRememberedOnTheDevice() = runTest {
        val planning = Planning()
        planning.queueOf("A")

        assertEquals(true, planning.api.foldBand(true).data().bandCollapsed)
        assertEquals(true, planning.api.load().data().bandCollapsed)
        assertEquals(false, planning.api.foldBand(false).data().bandCollapsed)
        planning.files.failSettings = true
        assertEquals(ErrorCode.OPEN_FAILED, failure(planning.api.foldBand(true)).code)
    }

    @Test
    fun aCoreWithoutAPlanningSaysSo() = runTest {
        val undo = AdvanceUndo("a", "A", null)
        val answers = listOf(
            NoPlanning.load(),
            NoPlanning.createSubject("A"),
            NoPlanning.advance(),
            NoPlanning.undoAdvance(undo),
            NoPlanning.makeCurrent("a"),
            NoPlanning.renameSubject("a", "A"),
            NoPlanning.moveSubject("a", true),
            NoPlanning.completeSubject("a"),
            NoPlanning.returnSubject("a"),
            NoPlanning.deleteSubject("a"),
            NoPlanning.linkWorkspace("a", 1),
            NoPlanning.foldBand(true),
        )

        answers.forEach { assertEquals(ErrorCode.OPEN_FAILED, failure(it).code) }
    }
}
