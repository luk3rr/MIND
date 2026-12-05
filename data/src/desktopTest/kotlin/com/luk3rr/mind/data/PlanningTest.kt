/*
 * Filename: PlanningTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.execSQL
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.core.planning.DueFilter
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.PlanFilter
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.planning.matches
import com.luk3rr.mind.core.planning.placedTasks
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlin.time.measureTimedValue

private const val START = 1_773_154_800_000L
private const val DAY_MS = 86_400_000L
private const val SUBJECTS = 30
private const val TASKS = 500

private fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data

private fun PlanView.titles() = queue.map { it.title }

/** The study planning over a real `planning.db`, in folders of its own that are removed after each test. */
@Suppress("TooManyFunctions") // one test per behaviour
class PlanningTest {
    private val root = Files.createTempDirectory("mind-planning").toFile()
    private var now = START

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun core(dir: File) = MindCore.open(dir.absolutePath, { now }, { 0 })

    private suspend fun folder(name: String): Pair<File, CoreApi> {
        val dir = File(root, name)
        val core = core(dir)
        core.dataFolder.start().data()
        return dir to core
    }

    private fun CoreApi.close() = (this as AutoCloseable).close()

    @Test
    fun thePlanningAppearsOnTheFirstWriteAndLeavesTheOtherDatabasesAlone() = runBlocking {
        val (dir, first) = folder("first")
        first.workspaces.create(WorkspaceCreateInput("Biologia")).data()
        first.planning.load().data()
        assertFalse(File(dir, "planning.db").exists())
        // Closed, so that everything written so far is in the file itself.
        first.close()
        val registry = File(dir, "app.db").readBytes()

        val core = core(dir)
        core.planning.createSubject("Álgebra").data()
        core.close()

        assertTrue(File(dir, "planning.db").exists())
        assertFalse(File(dir, "planning.db.new").exists())
        assertContentEquals(registry, File(dir, "app.db").readBytes())
    }

    @Test
    fun theQueueSurvivesClosingTheApp() = runBlocking {
        val (dir, first) = folder("reopen")
        listOf("Álgebra", "Biologia", "História").forEach { first.planning.createSubject(it).data() }
        first.planning.advance().data()
        first.close()
        now += DAY_MS

        val again = core(dir)
        val plan = again.planning.load().data()

        assertEquals(listOf("Álgebra", "Biologia", "História"), plan.titles())
        assertEquals("Biologia", plan.current?.title)
        assertEquals(listOf(1, null, null), plan.queue.map { it.daysSinceSeen })
        val advanced = again.planning.advance().data()
        assertEquals("Biologia", again.planning.undoAdvance(advanced.undo).data().current?.title)
        again.close()
        planningDb(dir) {
            assertEquals(listOf(listOf("9")), it.texts("SELECT count(*) FROM lane"))
            assertEquals(
                listOf(listOf("Teoria"), listOf("Questões")),
                it.texts("SELECT title FROM marker ORDER BY rank"),
            )
        }
    }

    @Test
    fun anActionThatFailsInTheMiddleKeepsNothing() = runBlocking {
        val (dir, core) = folder("atomic")
        core.planning.createSubject("Álgebra").data()
        core.close()
        planningDb(dir) {
            it.execSQL("CREATE TRIGGER broken BEFORE UPDATE ON queue BEGIN SELECT RAISE(ABORT, 'disk full'); END")
        }
        val before = contentOf(dir)

        val again = core(dir)
        // Advancing saves the date of the subject and then the queue: the first must not stay without the second.
        val failed = assertIs<Result.Fail>(again.planning.advance())

        assertEquals(ErrorCode.OPEN_FAILED, failed.error.code)
        again.close()
        assertEquals(before, contentOf(dir))
    }

    @Test
    fun syncedRowsAreNeverRemoved() = runBlocking {
        val (dir, core) = folder("delete")
        core.planning.createSubject("Álgebra").data()
        core.close()

        planningDb(dir) { database ->
            PLANNING_TABLES.filter { database.texts("SELECT count(*) FROM $it") != listOf(listOf("0")) }.forEach {
                assertFailsWith<Exception> { database.execSQL("DELETE FROM $it") }
            }
        }
    }

    @Test
    fun everyChangedRowIsNotedInOrderEvenWhenTheClockGoesBack() = runBlocking {
        val (dir, core) = folder("changes")
        core.planning.createSubject("Álgebra").data()
        planningDb(dir) {
            // The rows every device starts with are not changes.
            assertEquals(emptyList(), it.texts("SELECT uid FROM change WHERE entity = 'marker'"))
        }
        val first = changesOf(dir)
        now -= DAY_MS

        core.planning.advance().data()
        core.close()

        val after = changesOf(dir)
        // The subject and the queue changed again: one entry per row, moved to the end of the order, with later stamps.
        assertEquals(first.size, after.size)
        assertEquals(listOf("subject", "queue"), after.takeLast(2).map { it.entity })
        assertEquals(after.map { it.seq }.distinct(), after.map { it.seq })
        assertTrue(after.takeLast(2).all { change -> change.stamp > first.maxOf { it.stamp } })
        assertEquals(1, after.map { it.device }.distinct().size)
    }

    @Test
    fun threeDevicesThatChangedThingsApartEndUpEqual() = runBlocking {
        val devices = listOf("pc", "tablet", "laptop").map { folder(it) }
        val dirs = devices.map { it.first }
        val cores = devices.map { it.second }
        cores.forEachIndexed { index, core ->
            now += 1_000
            core.planning.createSubject("Assunto $index").data()
        }
        val seen = mutableMapOf<Pair<Int, Int>, Long>()
        fun send(from: Int, to: Int) {
            seen[from to to] = deliver(dirs[from], dirs[to], seen[from to to] ?: 0)
        }

        // The laptop never talks to the PC: what the PC made reaches it through the tablet.
        send(0, 1)
        send(1, 2)
        send(2, 1)
        send(1, 0)
        assertEquals(contentOf(dirs[0]), contentOf(dirs[2]))

        // Apart again: each moves its own queue; the latest change of each row wins everywhere.
        cores.forEach { core ->
            now += 1_000
            core.planning.advance().data()
        }
        repeat(2) {
            send(0, 1)
            send(1, 2)
            send(2, 1)
            send(1, 0)
        }

        assertEquals(contentOf(dirs[0]), contentOf(dirs[1]))
        assertEquals(contentOf(dirs[1]), contentOf(dirs[2]))
        val plans = cores.map { it.planning.load().data() }
        assertEquals(3, plans[0].queue.size)
        assertEquals(1, plans.distinct().size)
        // Asking again changes nothing.
        val settled = contentOf(dirs[0])
        seen.clear()
        send(1, 0)
        assertEquals(settled, contentOf(dirs[0]))
        cores.forEach { it.close() }
    }

    @Test
    fun theQueueIsOrganizedAndTheWorkspaceLinkSurvivesClosingTheApp() = runBlocking {
        val (dir, first) = folder("organize")
        val workspace = first.workspaces.create(WorkspaceCreateInput("Biologia")).data()
        first.openWorkspace(workspace.id).data()
        listOf("A", "B", "C").forEach { first.planning.createSubject(it).data() }
        val (a, b, c) = first.planning.load().data().queue.map { it.uid }
        first.planning.moveSubject(c, up = true).data()
        first.planning.completeSubject(a).data()
        first.planning.deleteSubject(b).data()
        first.planning.linkWorkspace(c, workspace.id).data()
        first.planning.foldBand(true).data()
        first.close()

        val again = core(dir)
        val plan = again.planning.load().data()

        assertEquals(listOf("C"), plan.titles())
        assertEquals(listOf("A"), plan.concluded.map { it.title })
        assertEquals("Biologia", plan.queue[0].workspace?.name)
        assertTrue(plan.bandCollapsed)
        again.openWorkspace(workspace.id).data()
        again.workspaces.delete(WorkspaceDeleteInput(workspace.id)).data()
        assertEquals(null, again.planning.load().data().queue[0].workspace)
        again.close()
        planningDb(dir) {
            // The deleted subject is only marked.
            assertEquals(listOf(listOf("3")), it.texts("SELECT count(*) FROM subject"))
        }
    }

    @Test
    fun theBoardSurvivesClosingTheApp() = runBlocking {
        val (dir, first) = folder("board")
        val subject = first.planning.createSubject("Álgebra").data().queue[0]
        val (todo, doing) = subject.lanes.map { it.uid }
        var plan = first.planning.addLane(subject.uid, "Revisando", LaneState.DOING).data()
        val review = plan.queue[0].lanes.last().uid
        first.planning.moveLane(review, up = true).data()
        first.planning.renameLane(todo, "Fila").data()
        first.planning.setLaneState(todo, LaneState.DOING).data()
        listOf("um", "dois", "três").forEach { first.planning.createTask(TaskDraft(subject.uid, todo, it)).data() }
        val tasks = first.planning.load().data().queue[0].tasks.map { it.uid }
        first.planning.moveTask(tasks[0], doing).data()
        first.planning.editTask(tasks[1], TaskDraft(subject.uid, review, "dois!")).data()
        first.planning.deleteTask(tasks[2]).data()
        plan = first.planning.deleteLane(doing, review).data()
        first.close()

        val again = core(dir)
        val lanes = again.planning.load().data().queue[0].lanes
        again.close()

        assertEquals(plan.queue[0].lanes, lanes)
        assertEquals(listOf("Fila", "Revisando", "Feito"), lanes.map { it.title })
        assertEquals(LaneState.DOING, lanes[0].state)
        assertEquals(listOf("dois!", "um"), lanes[1].tasks.map { it.title })
        planningDb(dir) {
            assertEquals(listOf(listOf("3")), it.texts("SELECT count(*) FROM task"))
            assertEquals(listOf(listOf("4")), it.texts("SELECT count(*) FROM lane"))
        }
    }

    @Test
    fun whatIsWrittenOnTasksSurvivesClosingTheApp() = runBlocking {
        val (dir, first) = folder("details")
        val subject = first.planning.createSubject("Álgebra").data().queue[0]
        val lane = subject.lanes[0].uid
        val parent = first.planning.createTask(TaskDraft(subject.uid, lane, "pai")).data().queue[0].tasks[0].uid
        val marker = first.planning.addMarker("Resumo").data().markers.last().uid
        val written = TaskDraft(
            subject.uid,
            lane,
            "filha",
            markers = setOf("marker-theory", marker),
            description = "linha um\nlinha dois",
            tags = listOf("Prova", "base"),
            due = "2026-12-05",
            parentUid = parent,
        )
        val child = first.planning.createTask(written).data().queue[0].tasks[1].uid
        // Unchecked and checked again: the same rows, marked and unmarked.
        first.planning.editTask(child, written.copy(markers = setOf(marker), tags = listOf("base"))).data()
        first.planning.editTask(child, written).data()
        first.planning.moveMarker(marker, up = true).data()
        first.planning.renameMarker(marker, "Resumos").data()
        first.planning.deleteMarker("marker-questions").data()
        val plan = first.planning.load().data()
        first.close()

        val again = core(dir)
        val read = again.planning.load().data()
        again.close()

        assertEquals(plan.queue, read.queue)
        assertEquals(listOf("Teoria", "Resumos"), read.markers.map { it.title })
        val task = read.queue[0].tasks[1]
        assertEquals(setOf("marker-theory", marker), task.markers)
        assertEquals("linha um\nlinha dois", task.description)
        assertEquals(listOf("base", "Prova"), task.tags)
        assertEquals("2026-12-05", task.due?.date)
        assertEquals("pai", task.parent?.title)
        planningDb(dir) {
            assertEquals(listOf(listOf("2")), it.texts("SELECT count(*) FROM task_marker"))
            assertEquals(listOf(listOf("2")), it.texts("SELECT count(*) FROM task_tag"))
        }
    }

    @Test
    fun aLargePlanningOpensFiltersAndChangesInUnderASecond() = runBlocking {
        val (dir, first) = folder("large")
        repeat(SUBJECTS) { first.planning.createSubject("Assunto $it").data() }
        val subjects = first.planning.load().data().queue
        repeat(TASKS) {
            val subject = subjects[it % SUBJECTS]
            val draft = TaskDraft(
                subject.uid,
                subject.lanes[it % 3].uid,
                "Tarefa $it",
                markers = setOf("marker-theory"),
                tags = listOf("t${it % 7}"),
                description = if (it % 5 == 0) "rever" else "",
            )
            first.planning.createTask(draft).data()
        }
        first.close()

        val core = core(dir)
        val (plan, opening) = measureTimedValue { core.planning.load().data() }
        val (found, filtering) = measureTimedValue {
            plan.placedTasks().filter(PlanFilter(tag = "t3", due = DueFilter.NONE)::matches)
        }
        val task = plan.queue[0].tasks[0]
        val changing = measureTime { core.planning.moveTask(task.uid, plan.queue[0].lanes[2].uid).data() }
        core.close()

        assertEquals(TASKS, plan.placedTasks().size)
        assertTrue(found.isNotEmpty())
        listOf(opening, filtering, changing).forEach { assertTrue(it < 1.seconds, "took $it") }
    }

    @Test
    fun theTwoNotesOfAnOlderPlanningBecomeTheDescriptionOfTheTask() = runBlocking {
        val (dir, first) = folder("older")
        first.close()
        val initial = GeneratedMigrations.planning.first()
        planningDb(dir) { database ->
            initial.sql.split("--> statement-breakpoint").forEach { database.execSQL(it.trim()) }
            database.execSQL("CREATE TABLE _migrations (id TEXT PRIMARY KEY, applied_at TEXT NOT NULL)")
            database.execSQL("INSERT INTO _migrations (id, applied_at) VALUES ('${initial.id}', 'x')")
            database.execSQL(
                "INSERT INTO subject (uid, title, rank, created_at) VALUES ('s', 'Álgebra', 'h', 'x')",
            )
            database.execSQL(
                "INSERT INTO lane (uid, subject_uid, title, state, rank, created_at) " +
                    "VALUES ('l', 's', 'A fazer', 'todo', 'h', 'x')",
            )
            listOf(
                "a" to ("parei" to "rever"),
                "b" to ("parei" to ""),
                "c" to ("" to "rever"),
            ).forEach { (uid, notes) ->
                val (stopped, review) = notes
                database.execSQL(
                    "INSERT INTO task (uid, subject_uid, lane_uid, title, stopped_at_note, review_note, rank, " +
                        "created_at) VALUES ('$uid', 's', 'l', '$uid', '$stopped', '$review', '$uid', 'x')",
                )
            }
        }

        val again = core(dir)
        val tasks = again.planning.load().data().queue[0].tasks
        again.close()

        assertEquals(listOf("parei\n\nRevisar: rever", "parei", "Revisar: rever"), tasks.map { it.description })
    }

    @Test
    fun aPlanningOfANewerVersionIsRefusedWithoutBeingChanged() = runBlocking {
        val (dir, core) = folder("newer")
        core.planning.createSubject("Álgebra").data()
        core.close()
        planningDb(dir) { it.execSQL("INSERT INTO _migrations (id, applied_at) VALUES ('9999_future.sql', 'x')") }
        val bytes = File(dir, "planning.db").readBytes()

        val again = core(dir)

        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, assertIs<Result.Fail>(again.planning.load()).error.code)
        assertIs<Result.Fail>(again.planning.createSubject("Biologia"))
        again.close()
        assertContentEquals(bytes, File(dir, "planning.db").readBytes())
    }
}
