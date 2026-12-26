/*
 * Filename: CardIdsSyncTest.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.sync.LogHead
import com.luk3rr.mind.core.sync.Merged
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

private const val START = 1_773_154_800_000L

private fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data

/** The identifiers of the cards on two devices with real databases, apart and then together. */
@Suppress("TooManyFunctions") // the steps of two devices, and one test per behaviour
class CardIdsSyncTest {
    private val root = scratchFolder("mind-card-ids")
    private var now = START

    @AfterTest
    fun clean() {
        root.deleteRecursively()
    }

    private fun core(dir: File): CoreApi = MindCore.open(dir.absolutePath, { now }, { 0 }).also {
        runBlocking { it.dataFolder.start().data() }
    }

    private fun CoreApi.close() = (this as AutoCloseable).close()

    private val CoreApi.log get() = (this as DefaultCoreApi).syncPlanning

    private suspend fun CoreApi.head(): LogHead = log.exchanging { it.head() }

    /** What a device does in an exchange: asks [from] for what it lacks and applies it. */
    private suspend fun CoreApi.pull(from: CoreApi) {
        now += 1_000
        val mine = head()
        val theirs = from.head()
        val since = log.exchanging { it.resume(theirs) }
        val batch = from.log.exchanging { it.export(since, mine.writer) }
        assertIs<Merged.Whole>(log.exchanging { it.merge(batch) })
        from.log.exchanging { it.noteSeen(mine.logId, batch.upTo) }
    }

    private suspend fun together(a: CoreApi, b: CoreApi) = repeat(3) {
        b.pull(a)
        a.pull(b)
    }

    private suspend fun CoreApi.plan(): PlanView = planning.load().data()

    private suspend fun CoreApi.add(title: String, subject: String = "Português") {
        now += 1_000
        val target = plan().queue.first { it.title == subject }
        planning.createTask(TaskDraft(target.uid, target.lanes[0].uid, title)).data()
    }

    private suspend fun CoreApi.ids() = plan().queue.flatMap { it.tasks }.map { "${it.id} ${it.title}" }.sorted()

    @Test
    fun cardsMadeApartWithTheSameNumberEndWithDifferentOnesOnBothDevices() = runBlocking {
        val a = core(File(root, "a"))
        val b = core(File(root, "b"))
        val subject = a.planning.createSubject("Português").data().queue[0].uid
        a.planning.setPrefix(subject, "PORT").data()
        a.add("um")
        together(a, b)

        a.add("do computador")
        b.add("do tablet")
        assertEquals(listOf("PORT-1 um", "PORT-2 do computador"), a.ids())
        assertEquals(listOf("PORT-1 um", "PORT-2 do tablet"), b.ids())
        together(a, b)

        val expected = listOf("PORT-1 um", "PORT-2 do computador", "PORT-3 do tablet")
        assertEquals(expected, a.ids())
        assertEquals(expected, b.ids())
        assertFalse(a.log.exchanging { it.pending(runBlocking { b.head() }) })
        a.close()
        b.close()
    }

    @Test
    fun aPrefixGivenApartToTwoSubjectsStaysWithTheOlderAndCardsMadeElsewhereAreNumbered() = runBlocking {
        val a = core(File(root, "a"))
        val b = core(File(root, "b"))
        a.planning.createSubject("Português").data()
        together(a, b)
        now += 1_000
        val economy = b.planning.createSubject("Economia").data().queue.first { it.title == "Economia" }.uid
        b.add("sem número")
        a.planning.setPrefix(a.plan().queue[0].uid, "PORT").data()
        b.planning.setPrefix(economy, "PORT").data()

        together(a, b)

        listOf(a, b).forEach { device ->
            assertEquals(listOf("PORT", null), device.plan().queue.map { it.prefix })
            assertEquals(listOf("PORT-1 sem número"), device.ids())
        }
        a.close()
        b.close()
    }

    @Test
    fun aPlanningOfTheFormatBeforeTheIdsIsConvertedAndItsCardsNumberedByAge() = runBlocking {
        val dir = File(root, "older")
        core(dir).close()
        BundledSQLiteDriver().open(File(dir, "planning.db").absolutePath).use { connection ->
            val driver = BundledSqlDriver(connection)
            MigrationRunner(driver) { "2026-03-10T15:00:00.000Z" }.apply(GeneratedMigrations.planning.take(3))
            driver.run(
                "INSERT INTO subject (uid, title, rank, created_at) VALUES ('s', 'Português', 'h', '1')",
                emptyList(),
            )
            driver.run(
                "INSERT INTO lane (uid, subject_uid, title, state, rank, created_at) " +
                    "VALUES ('l', 's', 'A fazer', 'todo', 'h', '1')",
                emptyList(),
            )
            // The newest is first on the board: the numbers follow the age, not the place.
            driver.run(
                "INSERT INTO task (uid, subject_uid, lane_uid, title, rank, created_at) " +
                    "VALUES ('b', 's', 'l', 'depois', 'a', '3'), ('a', 's', 'l', 'antes', 'z', '2')",
                emptyList(),
            )
        }
        val core = MindCore.open(dir.absolutePath, { now }, { 0 })

        core.planning.setPrefix("s", "PORT").data()

        assertEquals(listOf("PORT-1 antes", "PORT-2 depois"), core.ids())
        core.close()
    }
}
