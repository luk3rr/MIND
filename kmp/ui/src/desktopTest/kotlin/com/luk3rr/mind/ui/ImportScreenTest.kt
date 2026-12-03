/*
 * Filename: ImportScreenTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.luk3rr.mind.ui.app.FileChooser
import com.luk3rr.mind.ui.app.FileSaver
import com.luk3rr.mind.ui.app.PickedFile
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ImportScreenTest {
    private val sheet = PickedFile("cartoes.csv", "a;b\n".encodeToByteArray())

    private fun androidx.compose.ui.test.ComposeUiTest.open(
        import: ScriptedImport,
        chooser: FileChooser? = { sheet },
        saver: FileSaver? = null,
        readOnly: Boolean = false,
    ) {
        show(
            ScriptedCore(ScriptedStudy(cards(1)), readOnly = readOnly, imports = import, review = review()),
            pickFile = chooser,
            saveFile = saver,
        )
        goTo(Section.REVISAO)
        waitForIdle()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.start(import: ScriptedImport) {
        open(import)
        onNodeWithTag("import-open").performClick()
        onNodeWithTag("import-choose").performClick()
        waitForIdle()
    }

    @Test
    fun theImportNeedsAChooserAndTheRightToWrite() = runComposeUiTest {
        open(ScriptedImport(), chooser = null)
        onNodeWithTag("import-open").assertDoesNotExist()
    }

    @Test
    fun aChosenFileIsReadAndTheTotalsAndTheRowsAreShown() = runComposeUiTest {
        val import = ScriptedImport()
        start(import)
        onNodeWithTag(
            "import-totals",
        ).assertTextContains("5 linhas: 3 válidas, 1 com erro, 1 repetidas", substring = true)
        onNodeWithTag("import-topics").assertTextContains("Geografia, Figuras", substring = true)
        onNodeWithText("Linha 4 · Erro", substring = true).assertIsDisplayed()
        onNodeWithText("O verso do card não pode ficar vazio.").assertIsDisplayed()
        assertEquals("preview:card:cartoes.csv", import.calls.first())
    }

    @Test
    fun aFileTheCoreRefusesSaysWhy() = runComposeUiTest {
        start(ScriptedImport(reject = "Colunas obrigatórias ausentes: verso."))
        onNodeWithText("Colunas obrigatórias ausentes: verso.").assertIsDisplayed()
        onNodeWithTag("import-totals").assertDoesNotExist()
    }

    @Test
    fun theFilterAsksForOnlyTheRowsInOneStatus() = runComposeUiTest {
        val import = ScriptedImport()
        start(import)
        onNodeWithTag("import-filter-error").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("import-row-4").assertIsDisplayed()
        onNodeWithTag("import-row-2").assertDoesNotExist()
        assertTrue("rows:error:0" in import.calls)
    }

    @Test
    fun theRepeatedRowsStayOutUnlessThePersonAsksForThem() = runComposeUiTest {
        val import = ScriptedImport()
        start(import)
        onNodeWithTag("import-commit").assertTextContains("Importar 3 itens")
        onNodeWithTag("import-include-5").performScrollTo().performClick()
        onNodeWithTag("import-commit").assertTextContains("Importar 4 itens")
        onNodeWithTag("import-commit").performScrollTo().performClick()
        waitForIdle()
        assertTrue("commit:5" in import.calls)
        onNodeWithTag("import-outcome").assertTextContains("4 itens importados", substring = true)
    }

    @Test
    fun cancellingThrowsThePreviewAway() = runComposeUiTest {
        val import = ScriptedImport()
        start(import)
        onNodeWithTag("import-cancel").performScrollTo().performClick()
        waitForIdle()
        assertTrue("discard" in import.calls)
        onNodeWithTag("novo-open").assertIsDisplayed()
    }

    @Test
    fun theTemplateGoesToTheFileThePersonNames() = runComposeUiTest {
        val saved = mutableListOf<Pair<String, String>>()
        open(ScriptedImport(), saver = { name, bytes ->
            saved += name to bytes.decodeToString()
            true
        })
        onNodeWithTag("import-open").performClick()
        onNodeWithTag("import-kind-question").performClick()
        onNodeWithTag("import-template-xlsx").performClick()
        waitForIdle()
        assertEquals(listOf("modelo-questoes.xlsx" to "modelo question xlsx"), saved)
        onNodeWithTag("import-notice").assertTextContains("Template salvo.", substring = true)
    }
}
