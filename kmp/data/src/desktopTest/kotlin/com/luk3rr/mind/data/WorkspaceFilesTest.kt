/*
 * Filename: WorkspaceFilesTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L

private val KNOWN =
    KnownMigrations(
        app = GeneratedMigrations.app.map { it.id },
        workspace = GeneratedMigrations.workspace.map { it.id },
    )

private fun claimed(): File = copyFixtureDataDir("practice", "study").also {
    File(it, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
}

private fun coreOf(dir: File, ids: IdSource = IdSource { "abcdef01-0000-4000-8000-000000000001" }) = DefaultCoreApi(
    BundledStoreFactory(),
    dir.absolutePath,
    KNOWN,
    normalizer = TextNormalizer(::nfkc),
    ids = ids,
) { NOW }

/** The files a workspace leaves in the data folder, on a copy of the practice workspace. */
class WorkspaceFilesTest {
    @Test
    fun aCreatedWorkspaceHasItsFolderWithTheDatabaseAndTheFilesAndOpens() = runBlocking {
        val dir = claimed()
        val core = coreOf(dir)
        check(core.openWorkspace(1) is Result.Ok)
        val created = (core.workspaces.create(WorkspaceCreateInput("Nova")) as Result.Ok).data
        val folder = File(dir, "workspaces/abcdef01000040008000000000000001")
        assertTrue(File(folder, "workspace.db").isFile)
        assertTrue(File(folder, "files").isDirectory)
        assertTrue(core.openWorkspace(created.id) is Result.Ok)
        core.close()
    }

    @Test
    fun deletingKeepsTheFoldersThatAreNotInTheRegistry() = runBlocking {
        val dir = claimed()
        val orphan = File(dir, "workspaces/orphan").also { it.mkdirs() }
        File(orphan, "workspace.db").writeText("not a database")
        val core = coreOf(dir)
        check(core.openWorkspace(1) is Result.Ok)
        val created = (core.workspaces.create(WorkspaceCreateInput("Nova")) as Result.Ok).data
        assertIs<Result.Ok<*>>(core.workspaces.delete(WorkspaceDeleteInput(created.id)))
        assertTrue(File(dir, "workspaces/orphan/workspace.db").isFile)
        assertTrue(!File(dir, "workspaces/abcdef01000040008000000000000001").exists())
        assertEquals(setOf("orphan", "study"), File(dir, "workspaces").list().orEmpty().toSet())
        core.close()
    }

    @Test
    fun aFolderThatCannotBeMadeLeavesNothingBehindAndAnswersAFailure() = runBlocking {
        val dir = claimed()
        File(dir, "workspaces/abcdef01000040008000000000000001").writeText("a file where the folder goes")
        val core = coreOf(dir)
        check(core.openWorkspace(1) is Result.Ok)
        val failed = assertIs<Result.Fail>(core.workspaces.create(WorkspaceCreateInput("Nova")))
        assertEquals(ErrorCode.OPEN_FAILED, failed.error.code)
        assertEquals(1, (core.listWorkspaces() as Result.Ok).data.workspaces.size)
        core.close()
    }

    @Test
    fun aTransactionOfTheRegistryThatFailsChangesNothing() = runBlocking {
        val dir = claimed()
        val store = BundledStoreFactory().openWritableApp(dir.absolutePath)
        assertFailsWith<IllegalStateException> {
            store.write {
                insertWorkspace("Half", "half", "folder", "2026-03-10T15:00:00.000Z")
                error("a failure in the middle")
            }
        }
        assertEquals(1, store.workspaces().size)
        store.close()
    }

    @Test
    fun theKeyOfANameFollowsTheNormalFormOfTheLetters() {
        assertEquals("Ab", nfkc("Ａb"))
        assertEquals("1", nfkc("¹"))
    }
}
