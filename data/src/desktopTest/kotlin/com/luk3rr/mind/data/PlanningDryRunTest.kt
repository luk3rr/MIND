/*
 * Filename: PlanningDryRunTest.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanningDryRun
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.planning.TaskPlace
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

private const val START = 1_773_154_800_000L

private fun <T> Result<T>.data(): T = (this as? Result.Ok)?.data ?: error("failed: $this")

/** What the MCP tools of the planning rely on, over a real `planning.db`: dry runs undone, copies that persist. */
class PlanningDryRunTest {
    private val root = scratchFolder("mind-planning-dry")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    @Test
    fun aDryRunLeavesTheDatabaseAsItWasAndARealRunKeepsWhatItDid() = runBlocking {
        val dir = File(root, "dry")
        val core = MindCore.open(dir.absolutePath, { START }, { 0 })
        core.dataFolder.start().data()
        val subject = core.planning.createSubject("Álgebra").data().queue.single()
        val draft = { title: String -> TaskDraft(subject.uid, subject.lanes[0].uid, title) }
        core.planning.addTasks(listOf(draft("a"))).data()

        val dry = withContext(PlanningDryRun()) {
            core.planning.addTasks(listOf(draft("b"), draft("c")), TaskPlace.Start)
        }.data()
        assertEquals(listOf("b", "c", "a"), dry.plan.subject(subject.uid)!!.lanes[0].tasks.map { it.title })
        assertEquals(listOf("a"), core.planning.load().data().subject(subject.uid)!!.lanes[0].tasks.map { it.title })

        val real = core.planning.addTasks(listOf(draft("b"), draft("c")), TaskPlace.Start).data()
        (core as AutoCloseable).close()

        val reopened = MindCore.open(dir.absolutePath, { START }, { 0 })
        val tasks = reopened.planning.load().data().subject(subject.uid)!!.lanes[0].tasks
        assertEquals(listOf("b", "c", "a"), tasks.map { it.title })
        assertEquals(real.uids, tasks.take(2).map { it.uid })
        val archived = reopened.planning.archiveTask(real.uids[0]).data()
        assertEquals(listOf("c", "a"), archived.subject(subject.uid)!!.tasks.map { it.title })
        val restored = reopened.planning.restoreTask(real.uids[0]).data()
        assertNotEquals(real.uids[0], restored.uid)
        assertEquals(listOf("c", "a", "b"), restored.plan.subject(subject.uid)!!.tasks.map { it.title })
        (reopened as AutoCloseable).close()
    }
}
