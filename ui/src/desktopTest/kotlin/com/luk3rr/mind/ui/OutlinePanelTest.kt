/*
 * Filename: OutlinePanelTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

/** The search and the folding of the table of contents, on a computer, a tablet and a phone. */
@Suppress("TooManyFunctions") // one test for each thing the person does in the panel
@OptIn(ExperimentalTestApi::class)
class OutlinePanelTest {
    private val reader = ScriptedReader().apply {
        contents = listOf(
            OutlineEntry("Célula", 1, 0),
            OutlineEntry("Membrana", 2, 1),
            OutlineEntry("Tecidos", 3, 0),
        )
    }
    private val library = library()

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.read(width: Int = 1000, keyboardHints: Boolean = true) {
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library, reader = reader), width, keyboardHints)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("open-material-${library.materials[0].id}").performScrollTo()
        click("open-material-${library.materials[0].id}")
        // With no room beside the pages the panel starts closed.
        if (onAllNodesWithTag("reader-side").fetchSemanticsNodes().isEmpty()) {
            // On a phone the button of the panel is behind the menu.
            if (onAllNodesWithTag("reader-menu").fetchSemanticsNodes().isNotEmpty()) click("reader-menu")
            click("reader-panel")
        }
    }

    private fun ComposeUiTest.entries() =
        (0..2).filter { onAllNodesWithTag("reader-outline-$it").fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.search(text: String) {
        onNodeWithTag("reader-outline-query").performTextReplacement(text)
        waitForIdle()
    }

    private fun searchesAndFolds(width: Int, keyboardHints: Boolean) = runComposeUiTest {
        read(width, keyboardHints)
        assertEquals(listOf(0, 1, 2), entries())
        search("MEMBRANA")
        assertEquals(listOf(0, 1), entries())
        assertEquals(0, onAllNodesWithTag("reader-fold-0").fetchSemanticsNodes().size)
        search("enzima")
        assertEquals(emptyList(), entries())
        onNodeWithTag("reader-outline-none").assertTextContains("Nenhum resultado.")
        click("reader-outline-clear")
        assertEquals(listOf(0, 1, 2), entries())
        click("reader-fold-0")
        assertEquals(listOf(0, 2), entries())
        // A search looks inside what is folded, which is folded again afterwards.
        search("membrana")
        assertEquals(listOf(0, 1), entries())
        click("reader-outline-clear")
        assertEquals(listOf(0, 2), entries())
        onNodeWithTag("reader-outline-fold-all").assertIsNotEnabled()
        click("reader-outline-open-all")
        assertEquals(listOf(0, 1, 2), entries())
        click("reader-outline-fold-all")
        assertEquals(listOf(0, 2), entries())
    }

    @Test
    fun onAComputer() = searchesAndFolds(1000, true)

    @Test
    fun onATablet() = searchesAndFolds(800, false)

    @Test
    fun onAPhone() = searchesAndFolds(380, false)

    @Test
    fun theSectionOfThePageStaysMarkedWhenFolded() = runComposeUiTest {
        reader.lastPage = 2
        read()
        onNodeWithTag("reader-outline-1").assertIsSelected()
        click("reader-fold-0")
        onNodeWithTag("reader-outline-0").assertIsSelected()
    }

    @Test
    fun typingInTheSearchIsNotAShortcutAndEscClearsIt() = runComposeUiTest {
        read()
        click("reader-outline-query")
        onNodeWithTag("reader-outline-query").performTextInput("j")
        onNodeWithTag("reader-outline-query").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(listOf(0, 1, 2), entries())
        onNodeWithTag("reader-position").assertTextContains("Página 1 de 3")
        assertEquals(0, onAllNodesWithTag("reader-outline-clear").fetchSemanticsNodes().size)
    }

    @Test
    fun theSearchAndTheFoldsOutliveTheClosingOfThePanel() = runComposeUiTest {
        read()
        click("reader-fold-0")
        search("tec")
        click("reader-panel")
        click("reader-panel")
        assertEquals(listOf(2), entries())
        click("reader-outline-clear")
        assertEquals(listOf(0, 2), entries())
    }

    @Test
    fun aListWithoutSectionsHasNothingToFold() = runComposeUiTest {
        reader.contents = listOf(OutlineEntry("Começo", 1, 0))
        read()
        onNodeWithTag("reader-outline-query").assertExists()
        assertEquals(0, onAllNodesWithTag("reader-outline-fold-all").fetchSemanticsNodes().size)
        assertEquals(0, onAllNodesWithTag("reader-fold-0").fetchSemanticsNodes().size)
    }
}
