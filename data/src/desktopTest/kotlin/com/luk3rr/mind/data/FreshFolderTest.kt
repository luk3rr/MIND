/*
 * Filename: FreshFolderTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.store.KnownMigrations
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val FOLDER = "abcdef01000040008000000000000001"

private val KNOWN =
    KnownMigrations(
        app = GeneratedMigrations.app.map { it.id },
        workspace = GeneratedMigrations.workspace.map { it.id },
    )

private fun coreOf(dir: File) = DefaultCoreApi(
    BundledStoreFactory(),
    dir.absolutePath,
    KNOWN,
    normalizer = platformNormalizer,
    ids = IdSource { "abcdef01-0000-4000-8000-000000000001" },
) { NOW }

private fun scratch(): File = Files.createTempDirectory("mind-fresh").toFile().also { it.deleteOnExit() }

/** Starting from nothing, on a real disk, for who has no data to bring. */
class FreshFolderTest {
    @Test
    fun aMissingFolderAndAnEmptyOneAreEmptyAndAFileIsNot() = runBlocking {
        val root = scratch()
        assertTrue(coreOf(root).dataFolder.isEmpty())
        assertTrue(coreOf(File(root, "missing")).dataFolder.isEmpty())

        val file = File(root, "notes.txt").also { it.writeText("mine") }
        assertFalse(coreOf(root).dataFolder.isEmpty())
        assertFalse(coreOf(file).dataFolder.isEmpty())
        assertIs<Result.Fail>(coreOf(root).dataFolder.start())
        assertEquals(listOf("notes.txt"), root.list().orEmpty().toList())
    }

    @Test
    fun aFolderStartedFromNothingTakesWorkspacesAndOpensAgain() = runBlocking {
        val dir = File(scratch(), "new/data")
        val first = coreOf(dir)
        assertIs<Result.Ok<*>>(first.dataFolder.start())
        val created = (first.workspaces.create(WorkspaceCreateInput("Nova")) as Result.Ok).data
        first.close()

        val again = coreOf(dir)
        assertFalse(again.dataFolder.isEmpty())
        val opened = again.openWorkspace(created.id)
        assertFalse((opened as Result.Ok).data.readOnly)
        again.close()
    }

    @Test
    fun aWorkspaceOfAnOlderVersionIsBroughtUpToDateWhenItIsOpenedForWriting() = runBlocking {
        val dir = File(scratch(), "older/data")
        val first = coreOf(dir)
        assertIs<Result.Ok<*>>(first.dataFolder.start())
        val created = (first.workspaces.create(WorkspaceCreateInput("Antigo")) as Result.Ok).data
        first.close()
        val database = File(dir, "workspaces/$FOLDER/workspace.db")
        // The database as the version before the synchronization format left it.
        listOf("", "-wal", "-shm").forEach { File(database.path + it).delete() }
        migrateFile(database, frozenMigrations)

        val again = coreOf(dir)
        val opened = again.openWorkspace(created.id)
        assertFalse((opened as Result.Ok).data.readOnly)
        again.close()
        run(database, "SELECT uid FROM material")
        val copies = File(database.parentFile, FORMAT_BACKUPS).list().orEmpty()
        assertEquals(1, copies.size, "one copy of the database as it was")
    }
}

private fun run(database: File, vararg statements: String) {
    BundledSQLiteDriver().open(database.absolutePath).use { connection ->
        statements.forEach(connection::execSQL)
    }
}
