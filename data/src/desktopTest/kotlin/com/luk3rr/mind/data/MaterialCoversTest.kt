/*
 * Filename: MaterialCoversTest.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.core.ingestion.MaterialFile
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 1_700_000_000_000L
private const val LATER = 1_700_000_100_000L

private fun <T> Result<T>.value(): T {
    check(this is Result.Ok) { "failed: $this" }
    return data
}

/** A whole PNG that no PDF page draws, to tell a cover read from the file from one drawn again. */
private fun marker(): ByteArray = ByteArrayOutputStream().also {
    ImageIO.write(BufferedImage(3, 3, BufferedImage.TYPE_INT_RGB), "png", it)
}.toByteArray()

/** The covers of the materials kept in files, over the real core and real PDFs. */
@Suppress("TooManyFunctions") // one test per behaviour
class MaterialCoversTest {
    private val data = scratchFolder("mind-covers-")
    private val opened = mutableListOf<CoreApi>()

    @AfterTest
    fun remove() {
        opened.forEach { (it as AutoCloseable).close() }
        data.deleteRecursively()
    }

    private suspend fun core(): CoreApi = MindCore.open(data.absolutePath, { NOW }, { 0 }).also {
        opened += it
        if (!File(data, "app.db").exists()) it.dataFolder.start().value()
    }

    private fun close(core: CoreApi) {
        opened.remove(core)
        (core as AutoCloseable).close()
    }

    private suspend fun CoreApi.open(workspaceId: Int) = also { openWorkspace(workspaceId).value() }

    private fun pdf(pages: Int): ByteArray {
        val file = scratchFile("mind-cover-source", ".pdf")
        writeSyntheticPdf(file, pages)
        return file.readBytes()
    }

    private suspend fun CoreApi.workspace(): Int =
        workspaces.create(WorkspaceCreateInput("Estudos")).value().id.also { openWorkspace(it).value() }

    private suspend fun CoreApi.add(workspaceId: Int, name: String): Int {
        val output = materials.importFiles(workspaceId, listOf(MaterialFile(name, pdf(2)))).value()
        materials.awaitJobs()
        return checkNotNull(output.materials.singleOrNull()) { output.errors.toString() }.id
    }

    private suspend fun CoreApi.cover(workspaceId: Int, id: Int, redraw: Boolean = false) =
        library.cover(MaterialIdInput(workspaceId, id), redraw).value()

    private fun kept(): List<File> = File(data, "cache/materials").walkTopDown().filter { it.isFile }.toList()

    private fun original(): File = File(data, "workspaces").walkTopDown().single { it.name.endsWith(".pdf") }

    @Test
    fun theFirstAskDrawsAndTheNextOnesReadTheFileAcrossRuns() = runBlocking {
        val first = core()
        val workspace = first.workspace()
        val id = first.add(workspace, "a.pdf")
        assertTrue(kept().isEmpty())
        val drawn = assertNotNull(first.cover(workspace, id))
        assertContentEquals(drawn, kept().single().readBytes())
        kept().single().writeBytes(marker())
        assertContentEquals(marker(), first.cover(workspace, id))
        close(first)
        val again = core()
        assertContentEquals(marker(), again.open(workspace).cover(workspace, id))
    }

    @Test
    fun aChangedOriginalGetsAnotherCoverAndTheOldOneLeaves() = runBlocking {
        val core = core()
        val workspace = core.workspace()
        val id = core.add(workspace, "a.pdf")
        core.cover(workspace, id)
        val before = kept().single()
        before.writeBytes(marker())
        val file = original()
        file.writeBytes(pdf(3))
        file.setLastModified(LATER)
        val drawn = assertNotNull(core.cover(workspace, id))
        assertTrue(!drawn.contentEquals(marker()))
        assertEquals(1, kept().size)
        assertTrue(kept().single().name != before.name)
    }

    @Test
    fun aKeptCoverThatIsCutShortMissingOrRefusedIsDrawnAgain() = runBlocking {
        val core = core()
        val workspace = core.workspace()
        val id = core.add(workspace, "a.pdf")
        val drawn = assertNotNull(core.cover(workspace, id))
        val file = kept().single()
        file.writeBytes(drawn.copyOf(drawn.size / 2))
        assertContentEquals(drawn, core.cover(workspace, id))
        assertContentEquals(drawn, file.readBytes())
        file.writeText("not a picture")
        assertContentEquals(drawn, core.cover(workspace, id))
        file.delete()
        assertContentEquals(drawn, core.cover(workspace, id))
        // The screen asks again when what it got could not be shown.
        file.writeBytes(marker())
        assertContentEquals(drawn, core.cover(workspace, id, redraw = true))
    }

    @Test
    fun removedMaterialsAndWorkspacesTakeTheirCoversAway() = runBlocking {
        val core = core()
        val workspace = core.workspace()
        val one = core.add(workspace, "a.pdf")
        val two = core.add(workspace, "b.pdf")
        core.cover(workspace, one)
        core.cover(workspace, two)
        assertEquals(2, kept().size)
        core.library.delete(MaterialIdInput(workspace, one)).value()
        assertEquals(1, kept().size)
        core.workspaces.delete(WorkspaceDeleteInput(workspace)).value()
        assertTrue(kept().isEmpty())
    }

    @Test
    fun coversOfMaterialsThatNoLongerExistLeaveInTheNextRunAndNoBackupCarriesThem() = runBlocking {
        val first = core()
        val workspace = first.workspace()
        val id = first.add(workspace, "a.pdf")
        first.cover(workspace, id)
        val folder = kept().single().parentFile
        val orphan = File(folder, "gone-uid-10-20.png").also { it.writeBytes(marker()) }
        assertTrue(!folder.path.startsWith(File(data, "workspaces").path), "outside what a backup zips")
        close(first)
        core().open(workspace).cover(workspace, id)
        assertTrue(!orphan.exists())
        assertEquals(1, kept().size)
    }

    @Test
    fun whatIsNotAPdfHasNoCover() = runBlocking {
        val core = core()
        val workspace = core.workspace()
        val file = MaterialFile("notes.txt", "Some text of study to read.".repeat(20).encodeToByteArray())
        val id = core.materials.importFiles(workspace, listOf(file)).value().materials.single().id
        core.materials.awaitJobs()
        assertNull(core.cover(workspace, id))
        assertTrue(kept().isEmpty())
    }
}
