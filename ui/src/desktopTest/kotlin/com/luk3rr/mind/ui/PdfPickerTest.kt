/*
 * Filename: PdfPickerTest.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.acervo.BookStatus
import com.luk3rr.mind.ui.app.PdfChoice
import com.luk3rr.mind.ui.app.PdfKey
import com.luk3rr.mind.ui.app.PdfKeys
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.bookChoices
import com.luk3rr.mind.ui.app.pdfGroups
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Opening another PDF from the reader: the picker, what it lists and the ways to ask for it. */
@Suppress("TooManyFunctions") // one function per thing checked, and the steps they share
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class PdfPickerTest {
    private val reader = ScriptedReader()
    private val acervo = ScriptedAcervo(mutableListOf(book("a", "Cálculo"), book("b", "Álgebra")))

    private fun ComposeUiTest.openLibrary(width: Int = 1000, memory: Prefs = Prefs(), keys: PdfKeys? = null) {
        val core = ScriptedCore(ScriptedStudy(cards(1)), library = library(), reader = reader, acervo = acervo)
        memory.chosen["acervo.folder"] = "/livros"
        show(core, width = width, memory = memory, pdfKeys = keys)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
    }

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.read(material: Int) {
        onNodeWithTag("open-material-$material").performScrollTo()
        click("open-material-$material")
    }

    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun ComposeUiTest.waitFor(tag: String) = waitUntil(timeoutMillis = 5_000) { count(tag) == 1 }

    @Test
    fun thePlusAfterTheTabsOpensABookInANewTab() = runComposeUiTest {
        openLibrary()
        read(1)
        click("pdf-add")
        waitFor("picker-book-a")
        // The open one is listed too, and marked.
        onNodeWithTag("picker-material-1", useUnmergedTree = false).assertTextContains("aberto", substring = true)
        click("picker-book-a")
        waitFor("pdf-tab-1")
        onNodeWithTag("pdf-tab-1").assertIsSelected()
        assertEquals(0, count("picker-query"))
    }

    @Test
    fun theSearchAndTheKeysChooseAndEnterOpens() = runComposeUiTest {
        openLibrary()
        read(1)
        click("pdf-add")
        waitFor("picker-book-a")
        onNodeWithTag("picker-query").performTextInput("algebra")
        waitForIdle()
        assertEquals(0, count("picker-book-a"))
        onNodeWithTag("picker-query").performKeyInput { pressKey(Key.Enter) }
        waitFor("pdf-tab-1")
        onNodeWithTag("pdf-tab-1").assertTextContains("Álgebra", substring = true)
    }

    @Test
    fun choosingAnOpenOneGoesToItsTabAndClosingChangesNothing() = runComposeUiTest {
        openLibrary()
        read(1)
        click("pdf-add")
        waitFor("picker-material-1")
        click("picker-close")
        assertEquals(0, count("picker-query"))
        // The keys of the reader answer again without a click on it.
        onNodeWithTag("reader").assertIsFocused()
        click("pdf-add")
        waitFor("picker-material-1")
        click("picker-material-1")
        assertEquals(0, count("pdf-tab-1"))
        onNodeWithTag("pdf-tab-0").assertIsSelected()
    }

    @Test
    fun escClosesThePickerOfPdfs() = runComposeUiTest {
        openLibrary()
        read(1)
        click("pdf-add")
        waitFor("picker-material-1")
        escCloses("picker-close")
    }

    @Test
    fun theListAtTheCornerAndTheNarrowHeaderAskForAnotherToo() = runComposeUiTest {
        openLibrary(width = 500)
        read(1)
        click("pdf-add")
        waitFor("picker-book-a")
        click("picker-close")
        // Outside the reader.
        click("reader-back")
        click("pdfs-open")
        click("pdfs-add")
        waitFor("picker-book-a")
        click("picker-book-a")
        waitFor("reader")
        onNodeWithTag("pdfs-open").assertTextContains("Abertos (2)")
    }

    @Test
    fun ctrlTAsksForAnotherOnlyWhileAPdfIsOpen() = runComposeUiTest {
        val keys = PdfKeys()
        openLibrary(keys = keys)
        assertFalse(keys.onKey(ctrlT()))
        read(1)
        assertTrue(runOnIdle { keys.onKey(ctrlT()) })
        waitFor("picker-query")
    }

    @Test
    fun aClosedOneComesBackFirstAmongTheRecentInTheNextRun() {
        val memory = Prefs()
        runComposeUiTest {
            openLibrary(memory = memory)
            read(1)
            click("pdf-add")
            waitFor("picker-book-a")
            click("picker-book-a")
            waitFor("pdf-tab-1")
            click("pdf-close-1")
        }
        runComposeUiTest {
            openLibrary(memory = memory)
            click("pdfs-open")
            click("pdfs-add")
            waitFor("picker-book-a")
            onNodeWithText("Recentes").assertExists()
        }
    }

    @Test
    fun theRecentGoFirstAndTheSearchIgnoresAccents() {
        val books = listOf("Cálculo", "Álgebra", "Redes").map {
            PdfChoice(PdfKey.Book(it), it, "Acervo", "Maria Prado")
        }
        val material = PdfChoice(PdfKey.Material(1, 7), "Lista 4", "Algoritmos · material")
        val recent = listOf(PdfKey.Book("Redes"), PdfKey.Material(1, 7), PdfKey.Book("gone"), PdfKey.Book("Cálculo"))
        val open = setOf<PdfKey>(PdfKey.Book("Cálculo"))
        fun listed(query: String) = pdfGroups(listOf(material), books, recent, open, query, "Algoritmos")
            .map { group -> group.title to group.choices.map { it.title } }
        assertEquals(
            listOf(
                "Recentes" to listOf("Redes", "Lista 4"),
                "Livros do Acervo" to listOf("Álgebra", "Cálculo"),
            ),
            listed(""),
        )
        assertEquals(listOf("Livros do Acervo" to listOf("Álgebra")), listed("ALGEBRA prado"))
        assertEquals(emptyList(), listed("química"))
    }

    @Test
    fun onlyBooksThatOpenOnThisDeviceAreListed() {
        val books = listOf(
            book("ok", "Um"),
            book("new", "Dois", status = BookStatus.NEW),
            book("locked", "Três", status = BookStatus.LOCKED),
            book("missing", "Quatro", status = BookStatus.MISSING),
            book("hidden", "Cinco").copy(hidden = true),
            book("away", "Seis").copy(here = false),
        )
        assertEquals(listOf("Um", "Dois"), bookChoices(books).map { it.title })
    }

    private fun ctrlT() = KeyEvent(Key.T, KeyEventType.KeyDown, isCtrlPressed = true)
}
