/*
 * Filename: WorkspacesApiTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.WorkspaceRenameInput
import com.luk3rr.mind.core.study.MemoryWorkspace
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private fun counting(): IdSource {
    var issued = 0
    return IdSource { "0000-${++issued}" }
}

class WorkspacesApiTest {
    @Test
    fun creatingAddsTheRegistryRowAndTheFolderUnderTheNewIdentifier() = runTest {
        val app = MemoryApp()
        val core = openCore(MemoryWorkspace(), counting(), app)
        val created = core.workspaces.create(WorkspaceCreateInput("  Estatística \t 1 ")).data()
        assertEquals("Estatística 1", created.name)
        assertEquals("2026-03-10T15:00:00.000Z", created.createdAt)
        assertEquals(2, created.id)
        assertEquals("00001", app.rows.last().folder)
        assertTrue("00001" in app.folders)
        assertEquals(listOf("Estatística 1", "One"), core.listWorkspaces().data().workspaces.map { it.name })
    }

    @Test
    fun theNameIsCheckedAndItsKeyIgnoresCaseAndWidth() = runTest {
        val app = MemoryApp()
        val core = openCore(MemoryWorkspace(), counting(), app, normalizer = TextNormalizer { it.replace("Ｗ", "W") })
        core.workspaces.create(WorkspaceCreateInput("Ｗide")).data()
        val same = assertIs<Result.Fail>(core.workspaces.create(WorkspaceCreateInput("WIDE")))
        assertEquals("Já existe um workspace com esse nome.", same.error.message)
        assertEquals("Nome já em uso.", same.error.fields?.single()?.message)
        val empty = assertIs<Result.Fail>(core.workspaces.create(WorkspaceCreateInput("  \n ")))
        assertEquals("O nome do workspace não pode ser vazio.", empty.error.message)
        val long = assertIs<Result.Fail>(core.workspaces.create(WorkspaceCreateInput("x".repeat(81))))
        assertEquals("O nome pode ter no máximo 80 caracteres.", long.error.message)
        core.workspaces.create(WorkspaceCreateInput("x".repeat(80))).data()
        assertEquals(3, app.rows.size)
        assertEquals(3, app.folders.size)
    }

    @Test
    fun aFailureBetweenTheFolderAndTheRegistryLeavesNoFolderBehind() = runTest {
        val app = MemoryApp()
        val core = openCore(MemoryWorkspace(), counting(), app)
        app.failInsert = true
        val failed = assertIs<Result.Fail>(core.workspaces.create(WorkspaceCreateInput("New")))
        assertEquals(ErrorCode.OPEN_FAILED, failed.error.code)
        assertEquals(1, app.rows.size)
        assertEquals(setOf("one"), app.folders)
        app.failInsert = false
        app.failFolder = true
        assertEquals(
            ErrorCode.OPEN_FAILED,
            assertIs<Result.Fail>(core.workspaces.create(WorkspaceCreateInput("New"))).error.code,
        )
        assertEquals(1, app.rows.size)
    }

    @Test
    fun renamingChangesTheNameOfTheRowAndOfTheOpenSession() = runTest {
        val app = MemoryApp()
        val core = openCore(MemoryWorkspace(), counting(), app)
        core.workspaces.create(WorkspaceCreateInput("Other")).data()
        val taken = assertIs<Result.Fail>(core.workspaces.rename(WorkspaceRenameInput(2, " one ")))
        assertEquals(ErrorCode.VALIDATION_ERROR, taken.error.code)
        assertEquals(
            ErrorCode.WORKSPACE_NOT_FOUND,
            assertIs<Result.Fail>(core.workspaces.rename(WorkspaceRenameInput(9, "X"))).error.code,
        )
        val empty = assertIs<Result.Fail>(core.workspaces.rename(WorkspaceRenameInput(1, " ")))
        assertEquals("name", empty.error.fields?.single()?.field)
        val renamed = core.workspaces.rename(WorkspaceRenameInput(1, "  ONE  ")).data()
        assertEquals("ONE", renamed.name)
        assertEquals("2026-01-01T00:00:00.000Z", renamed.createdAt)
        assertEquals("ONE", core.openWorkspace(1).data().name)
        assertEquals("Other", app.rows.first { it.id == 2 }.name)
    }

    @Test
    fun deletingRemovesTheRowTheFolderAndTheOpenSessionAndTheTimer() = runTest {
        val app = MemoryApp()
        val core = openCore(MemoryWorkspace(), counting(), app)
        core.workspaces.create(WorkspaceCreateInput("Other")).data()
        app.folders += "orphan"
        core.time.activity(TimeActivityInput(1, ActivitySource.CARDS)).data()
        core.workspaces.delete(WorkspaceDeleteInput(1)).data()
        assertEquals(listOf("Other"), app.rows.map { it.name })
        assertEquals(setOf("00001", "orphan"), app.folders)
        assertEquals(
            ErrorCode.WORKSPACE_NOT_FOUND,
            assertIs<Result.Fail>(core.time.state(WorkspaceOnlyInput(1))).error.code,
        )
        assertEquals(
            ErrorCode.WORKSPACE_NOT_FOUND,
            assertIs<Result.Fail>(core.workspaces.delete(WorkspaceDeleteInput(1))).error.code,
        )
        assertNotNull(app.folders.firstOrNull { it == "orphan" })
    }

    @Test
    fun aFolderThatCannotBeRemovedDoesNotStopTheDeletion() = runTest {
        val app = MemoryApp()
        val core = openCore(MemoryWorkspace(), counting(), app)
        app.folderStays = true
        core.workspaces.delete(WorkspaceDeleteInput(1)).data()
        assertTrue(app.rows.isEmpty())
        assertTrue("one" in app.folders)
    }

    @Test
    fun aFolderThatIsNotTheAppsOwnCopyRefusesEveryChange() = runTest {
        val factory = Memory(MemoryWorkspace()).also { it.marker = null }
        val core = openCore(MemoryWorkspace(), factory = factory)
        val refused = assertIs<Result.Fail>(core.workspaces.create(WorkspaceCreateInput("New")))
        assertEquals(ErrorCode.VALIDATION_ERROR, refused.error.code)
        assertEquals("A gravação ainda não foi liberada nesta pasta.", refused.error.message)
        assertIs<Result.Fail>(core.workspaces.rename(WorkspaceRenameInput(1, "X")))
        assertIs<Result.Fail>(core.workspaces.delete(WorkspaceDeleteInput(1)))
        assertEquals(1, factory.app.rows.size)
    }

    @Test
    fun workspacesThatStartWithANumberAreListedByItsValue() = runTest {
        val core = openCore(MemoryWorkspace(), counting(), MemoryApp())
        listOf("10. Dez", "1. Um", "2. Dois").forEach { core.workspaces.create(WorkspaceCreateInput(it)).data() }
        val listed = core.listWorkspaces().data().workspaces.map { it.name }
        assertEquals(listOf("1. Um", "2. Dois", "10. Dez", "One"), listed)
    }
}
