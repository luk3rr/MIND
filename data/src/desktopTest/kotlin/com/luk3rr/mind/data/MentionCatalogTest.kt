/*
 * Filename: MentionCatalogTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.MaterialRenameInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.WorkspaceRenameInput
import com.luk3rr.mind.core.ingestion.MaterialFile
import com.luk3rr.mind.core.mentions.MentionKind
import com.luk3rr.mind.core.mentions.MentionStatus
import com.luk3rr.mind.core.planning.TaskDraft
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NOW = 1_773_154_800_000L

/** Mentions over a real data folder: they follow renames and tell what was deleted. */
class MentionCatalogTest {
    private val root = scratchFolder("mind-mentions")
    private val core = runBlocking { MindCore.open(root.absolutePath, { NOW }, { 0 }) }

    @AfterTest
    fun remove() {
        (core as AutoCloseable).close()
        root.deleteRecursively()
    }

    private fun <T> Result<T>.data(): T = (this as Result.Ok).data

    @Test
    fun aMentionFollowsItsTargetAndTellsWhenItIsGone() = runBlocking {
        core.dataFolder.start()
        core.workspaces.create(WorkspaceCreateInput("Biologia")).data()
        val workspace = core.listWorkspaces().data().workspaces.single().id
        core.openWorkspace(workspace).data()
        val file = MaterialFile("Guia antigo.md", "A célula é a unidade básica da vida.".encodeToByteArray())
        core.materials.importFiles(workspace, listOf(file)).data()
        val material = core.library.list(WorkspaceOnlyInput(workspace)).data().materials.single()
        val subject = core.planning.createSubject("Português").data().queue.single()
        core.planning.createTask(TaskDraft(subject.uid, subject.lanes.first().uid, "Crase")).data()

        val index = core.mentions.index().data()
        val found = index.search("guia").single()
        assertEquals("Biologia", found.where)
        val mention = core.mentions.link(found).data()
        val card = index.search("cra").single { it.kind == MentionKind.CARD }
        assertEquals("Português", card.where)

        core.library.rename(MaterialRenameInput(workspace, material.id, "Guia novo")).data()
        core.workspaces.rename(WorkspaceRenameInput(workspace, "Células")).data()
        val renamed = core.mentions.index().data().resolve(mention.ref)
        assertEquals(MentionStatus.FOUND, renamed.status)
        assertEquals("Guia novo", renamed.target?.name)

        core.library.delete(MaterialIdInput(workspace, material.id)).data()
        assertEquals(MentionStatus.MISSING, core.mentions.index().data().resolve(mention.ref).status)
    }
}
