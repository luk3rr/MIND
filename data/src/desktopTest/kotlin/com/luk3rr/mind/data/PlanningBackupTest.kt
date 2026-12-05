/*
 * Filename: PlanningBackupTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val START = 1_773_154_800_000L

private fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data

private class Collected : ByteSink {
    private val out = ByteArrayOutputStream()

    override suspend fun write(bytes: ByteArray, length: Int) = out.write(bytes, 0, length)

    fun bytes(): ByteArray = out.toByteArray()
}

/** The backup of the planning over real files, in folders of its own that are removed after each test. */
@Suppress("TooManyFunctions") // one test per behaviour, and what they share
class PlanningBackupTest {
    private val root = Files.createTempDirectory("mind-planning-backup").toFile()

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun core(dir: File) = MindCore.open(dir.absolutePath, { START }, { 0 }, appVersion = "9.9.9")

    private suspend fun folder(name: String): Pair<File, CoreApi> {
        val dir = File(root, name)
        val core = core(dir)
        core.dataFolder.start().data()
        return dir to core
    }

    private fun CoreApi.close() = (this as AutoCloseable).close()

    /** The members of a zip as name and bytes. */
    private fun members(zip: File): Map<String, ByteArray> = ZipFile(zip).use { file ->
        file.entries().asSequence().associate { entry ->
            entry.name to file.getInputStream(entry).use { it.readBytes() }
        }
    }

    private fun members(bytes: ByteArray): Map<String, ByteArray> =
        members(File(root, "read.zip").also { it.writeBytes(bytes) })

    private fun <T> database(bytes: ByteArray, block: (SQLiteConnection) -> T): T {
        val file = File(root, "read.db").also { it.writeBytes(bytes) }
        return BundledSQLiteDriver().open(file.absolutePath).use(block)
    }

    /** A data folder whose planning stopped at the first format, with a note of each of the two kinds. */
    private suspend fun olderPlanning(name: String): File {
        val (dir, core) = folder(name)
        core.close()
        val path = File(dir, "planning.db").absolutePath
        BundledSQLiteDriver().open(path).use { connection ->
            val driver = BundledSqlDriver(connection)
            MigrationRunner(driver) { "2026-03-10T15:00:00.000Z" }.apply(GeneratedMigrations.planning.take(1))
            driver.run(
                "INSERT INTO task (uid, subject_uid, lane_uid, title, stopped_at_note, review_note, rank, " +
                    "created_at) VALUES ('t', 's', 'l', 'Funções', 'Composta', 'Inversa', 'h', 'x')",
                emptyList(),
            )
        }
        return dir
    }

    private fun kept(dir: File): List<File> = File(dir, PLANNING_BACKUPS).listFiles().orEmpty().sortedBy { it.name }

    @Test
    fun theBackupHoldsAManifestAndAWholeCopyOfThePlanning() = runBlocking {
        val (_, core) = folder("one")
        core.planning.createSubject("Álgebra").data()
        val sink = Collected()

        assertEquals("mind-planejamento-2026-03-10.zip", core.planning.backupFileName().data())
        core.planning.exportBackup(sink).data()

        val found = members(sink.bytes())
        assertEquals(setOf("manifest.json", "planning.db"), found.keys)
        val manifest = found.getValue("manifest.json").decodeToString()
        assertContains(manifest, "\"format\": \"mind-planning\"")
        assertContains(manifest, "\"app_version\": \"9.9.9\"")
        assertContains(manifest, "\"schema_revision\": \"${GeneratedMigrations.planning.last().id}\"")
        val titles = database(found.getValue("planning.db")) { it.texts("SELECT title FROM subject") }
        assertEquals(listOf(listOf<String?>("Álgebra")), titles)
        core.close()
    }

    @Test
    fun aFolderOnlyBeingReadCanStillBeExported() = runBlocking {
        val (dir, core) = folder("read")
        core.planning.createSubject("Álgebra").data()
        core.close()
        // Without the marker the folder is not the app's own, so nothing may be written in it.
        assertTrue(File(dir, ".mind-kmp-data").delete())
        val reader = core(dir)
        assertFalse(reader.planning.load().data().writable)

        reader.planning.exportBackup(Collected()).data()
        reader.close()
    }

    @Test
    fun thereIsNothingToExportBeforeTheFirstSubject() = runBlocking {
        val (dir, core) = folder("empty")

        val refused = assertIs<Result.Fail>(core.planning.exportBackup(Collected()))

        assertEquals(ErrorCode.VALIDATION_ERROR, refused.error.code)
        assertFalse(File(dir, "planning.db").exists())
        core.close()
    }

    @Test
    fun anOlderPlanningIsKeptAsItWasBeforeItIsConverted() = runBlocking {
        val dir = olderPlanning("older")
        val core = core(dir)

        core.planning.load().data()
        core.close()

        val copy = kept(dir).single()
        assertTrue(copy.name.endsWith("-before-0001_task_description.zip"), copy.name)
        val found = members(copy)
        assertContains(found.getValue("manifest.json").decodeToString(), "\"schema_revision\": \"0000_init.sql\"")
        val notes = database(found.getValue("planning.db")) {
            it.texts("SELECT stopped_at_note, review_note FROM task")
        }
        assertEquals(listOf(listOf<String?>("Composta", "Inversa")), notes)
        val converted = planningDb(dir) { it.texts("SELECT description FROM task") }
        assertEquals(listOf(listOf<String?>("Composta\n\nRevisar: Inversa")), converted)
    }

    @Test
    fun nothingIsConvertedWhenTheCopyCannotBeMade() = runBlocking {
        val dir = olderPlanning("blocked")
        // A file where the folder of the copies should be.
        File(dir, PLANNING_BACKUPS).writeText("in the way")
        val core = core(dir)

        assertIs<Result.Fail>(core.planning.load())
        core.close()

        val columns = planningDb(dir) { it.texts("SELECT stopped_at_note FROM task") }
        assertEquals(listOf(listOf<String?>("Composta")), columns)
    }

    @Test
    fun aCurrentPlanningIsOpenedWithoutTakingCopies() = runBlocking {
        val (dir, core) = folder("current")
        core.planning.createSubject("Álgebra").data()
        core.close()
        val again = core(dir)

        again.planning.load().data()
        again.close()

        assertFalse(File(dir, PLANNING_BACKUPS).exists())
    }
}
