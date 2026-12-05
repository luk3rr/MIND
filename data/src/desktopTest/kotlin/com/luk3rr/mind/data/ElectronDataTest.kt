/*
 * Filename: ElectronDataTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.WorkspaceSession
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.KnownMigrations
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val DATABASE = "workspaces/sample/workspace.db"

private fun coreOf(dir: File) = DefaultCoreApi(
    BundledStoreFactory(),
    dir.absolutePath,
    KnownMigrations(GeneratedMigrations.app.map { it.id }, GeneratedMigrations.workspace.map { it.id }),
    normalizer = platformNormalizer,
    ids = IdSource { "abcdef01-0000-4000-8000-000000000001" },
) { NOW }

/** A data folder as the Electron app left it: the frozen databases it recorded, without the marker of this app. */
class ElectronDataTest {
    @Test
    fun itsWorkspaceAsksForTheClaimAndThenOpensWithEverythingKept() = runBlocking {
        val dir = copySampleDataDir(migrated = false)
        try {
            val database = File(dir, DATABASE)
            val frozen = sha256(database)
            val core = coreOf(dir)
            val id = (core.listWorkspaces() as Result.Ok).data.workspaces.single().id

            val refused = assertIs<Result.Fail>(core.openWorkspace(id))
            assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, refused.error.code)
            assertTrue(core.needsClaimToOpen(id))
            assertFalse(File(dir, ".mind-kmp-data").exists())
            assertEquals(frozen, sha256(database))

            val claimed = assertIs<Result.Ok<WorkspaceSession>>(core.claimDataFolder(id))
            assertFalse(claimed.data.readOnly)
            assertTrue((core.listItems(id) as Result.Ok).data.items.isNotEmpty())
            assertEquals(1, File(database.parentFile, FORMAT_BACKUPS).list().orEmpty().size)
            core.close()
        } finally {
            dir.deleteRecursively()
        }
        Unit
    }
}
