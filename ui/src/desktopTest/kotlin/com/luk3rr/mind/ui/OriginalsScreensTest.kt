/*
 * Filename: OriginalsScreensTest.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.luk3rr.mind.core.sync.FileStage
import com.luk3rr.mind.core.sync.FileState
import com.luk3rr.mind.core.sync.FilesStatus
import com.luk3rr.mind.core.sync.LiveState
import com.luk3rr.mind.ui.app.BibliotecaModel
import com.luk3rr.mind.ui.app.BibliotecaScreen
import com.luk3rr.mind.ui.app.DispositivosScreen
import com.luk3rr.mind.ui.app.LibraryOriginals
import com.luk3rr.mind.ui.app.LocalPdfReader
import com.luk3rr.mind.ui.app.ReaderTarget
import com.luk3rr.mind.ui.app.SyncModel
import com.luk3rr.mind.ui.theme.MindTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WIDE = 1800
private const val TALL = 1200
private const val MB = 1024L * 1024L

internal fun queued(materialId: Int, title: String, stage: FileStage, size: Long = 32 * MB, done: Long = 0) =
    FileState("1/$materialId", "sync-1", title, size, stage, done, "Notebook".takeIf { stage == FileStage.FETCHING })
        .copy(place = "Biologia")

/** The originals of the materials in the library and in the screen of the devices. */
@OptIn(ExperimentalTestApi::class)
class OriginalsScreensTest {
    private fun ComposeUiTest.screen(content: @Composable () -> Unit) = setContent {
        AttachBack()
        MindTheme(darkTheme = false) {
            Surface(color = MaterialTheme.colorScheme.background) { content() }
        }
    }

    private fun library(sync: ScriptedSync, missing: List<Int>): BibliotecaModel {
        val library = library().also { it.missing = missing }
        return BibliotecaModel(ScriptedCore(ScriptedStudy(cards(1)), library = library), 1, LibraryOriginals(sync, 1))
    }

    @Test
    fun eachMaterialSaysWhereItsOriginalIsAndALargeOneIsFetchedOnRequest() = runDesktopComposeUiTest(WIDE, TALL) {
        val sync = ScriptedSync(status())
        sync.queue.value = FilesStatus(
            true,
            listOf(
                queued(2, "Notas de geologia", FileStage.FETCHING, size = 2 * MB, done = MB),
                queued(3, "Arquivo corrompido", FileStage.TOO_LARGE, size = 300 * MB),
            ),
        )
        val model = library(sync, missing = listOf(2, 3))
        screen { BibliotecaScreen(model, canWrite = true) }
        waitForIdle()
        onNodeWithTag("state-1", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("state-3", useUnmergedTree = true).assertExists()
        chooseFromMenu("more-material-1", "details-1")
        onNodeWithTag("original-here-1").assertIsDisplayed()
        onNodeWithTag("details-close").performClick()
        chooseFromMenu("more-material-2", "details-2")
        onNodeWithTag("original-state-2").assertTextContains("Baixando · 50%")
        onNodeWithTag("details-close").performClick()
        chooseFromMenu("more-material-3", "details-3")
        onNodeWithTag("original-state-3").assertTextContains("Acima de 200 MB · 300,0 MB")
        onNodeWithTag("original-fetch-3").performClick()
        waitForIdle()
        assertEquals(listOf("fetch:1:3"), sync.calls)
    }

    @Test
    fun readingAMaterialWhoseOriginalIsMissingSaysWhyAndPutsItFirst() = runDesktopComposeUiTest(WIDE, TALL) {
        val sync = ScriptedSync(status())
        sync.queue.value = FilesStatus(true, listOf(queued(2, "Notas de geologia", FileStage.QUEUED)))
        val model = library(sync, missing = listOf(2))
        val opened = mutableListOf<ReaderTarget>()
        screen {
            CompositionLocalProvider(LocalPdfReader provides { target: ReaderTarget -> opened += target }) {
                BibliotecaScreen(model, canWrite = true)
            }
        }
        waitForIdle()
        onNodeWithTag("open-material-2").performClick()
        waitForIdle()
        onNodeWithText("O PDF ainda está chegando").assertIsDisplayed()
        onNodeWithTag("arriving-text").assertTextContains("passou à frente", substring = true)
        assertEquals(listOf("fetch:1:2"), sync.calls)
        onNodeWithTag("arriving-ok").performClick()
        onNodeWithTag("open-material-1").performClick()
        waitForIdle()
        assertEquals(listOf(ReaderTarget(1)), opened)
    }

    @Test
    fun escClosesTheWarningThatAPdfIsStillArriving() = runDesktopComposeUiTest(WIDE, TALL) {
        val sync = ScriptedSync(status())
        sync.queue.value = FilesStatus(true, listOf(queued(2, "Notas de geologia", FileStage.QUEUED)))
        val model = library(sync, missing = listOf(2))
        screen {
            CompositionLocalProvider(LocalPdfReader provides { _: ReaderTarget -> }) {
                BibliotecaScreen(model, canWrite = true)
            }
        }
        waitForIdle()
        onNodeWithTag("open-material-2").performClick()
        escCloses("arriving-ok")
    }

    @Test
    fun aFileThatArrivesIsReadAgainAsHere() = runDesktopComposeUiTest(WIDE, TALL) {
        val sync = ScriptedSync(status())
        sync.queue.value = FilesStatus(true, listOf(queued(2, "Notas de geologia", FileStage.FETCHING, done = MB)))
        val library = library().also { it.missing = listOf(2) }
        val model =
            BibliotecaModel(ScriptedCore(ScriptedStudy(cards(1)), library = library), 1, LibraryOriginals(sync, 1))
        screen { BibliotecaScreen(model, canWrite = true) }
        waitForIdle()
        onNodeWithTag("state-2", useUnmergedTree = true).assertExists()
        chooseFromMenu("more-material-2", "details-2")
        onNodeWithTag("original-state-2").assertIsDisplayed()
        library.missing = emptyList()
        sync.queue.value = FilesStatus()
        waitForIdle()
        onNodeWithTag("original-here-2").assertIsDisplayed()
    }

    @Test
    fun theDevicesSayWhatIsArrivingWhatIsUpToDateAndWhyAFileDidNotCome() = runDesktopComposeUiTest(1000, TALL) {
        val sync = ScriptedSync(status().copy(live = LiveState.LIVE))
        val model = SyncModel(sync)
        screen { DispositivosScreen(model, { 0 }) }
        waitForIdle()
        onNodeWithTag("files-state").assertTextContains("✓ Em dia")

        sync.queue.value = FilesStatus(
            true,
            listOf(
                queued(2, "Capítulo 3", FileStage.FETCHING, done = 18 * MB),
                queued(4, "Lista 2", FileStage.QUEUED, size = 2 * MB),
                queued(5, "Atlas", FileStage.TOO_LARGE, size = 300 * MB),
                queued(6, "Resumo", FileStage.NO_SPACE),
            ),
        )
        waitForIdle()
        onNodeWithTag("files-state").assertTextContains("↓ Baixando")
        onNodeWithTag("files-current").assertTextContains(
            "Agora: Capítulo 3 (Biologia), 18,0 MB de 32,0 MB, de Notebook",
        )
        onNodeWithText("Lista 2 (Biologia) · 2,0 MB").assertIsDisplayed()
        val notes = onAllNodesWithTag("files-note").fetchSemanticsNodes().size
        assertEquals(2, notes)

        sync.flow.value = sync.flow.value.copy(live = LiveState.PAUSED)
        waitForIdle()
        onNodeWithTag("files-state").assertTextContains("❚❚ Pausado")
        assertTrue(sync.calls.isEmpty())
    }
}
