/*
 * Filename: FreshFolderTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.store.KnownMigrations
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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

    /**
     * The folder made from nothing is left in `build/reopen`, for the TypeScript core to open
     * (`scripts/parity/reopen.ts`).
     */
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

        val target =
            File(checkNotNull(System.getProperty("mind.reopenDir")) { "mind.reopenDir is not set" }, "fresh-folder")
        target.deleteRecursively()
        dir.copyRecursively(target)
        File(target, "expected.json").writeText(
            buildJsonObject {
                put("workspaceFolder", FOLDER)
                put("cardState", buildJsonArray { })
                put("reviewLog", buildJsonArray { })
                put(
                    "workspaces",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("id", created.id)
                                put("name", "Nova")
                            },
                        )
                    },
                )
            }.toString(),
        )
    }
}
