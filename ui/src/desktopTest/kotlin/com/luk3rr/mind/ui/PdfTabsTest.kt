/*
 * Filename: PdfTabsTest.kt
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
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.BackKey
import com.luk3rr.mind.ui.app.PdfKeys
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Several PDFs open at once: the tabs, the list at the top right corner and what each one keeps. */
@Suppress("TooManyFunctions") // one function per thing checked, and the steps they share
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class PdfTabsTest {
    private val reader = ScriptedReader()
    private val acervo = ScriptedAcervo(mutableListOf(book("a", "Cálculo")))

    private fun ComposeUiTest.openLibrary(
        width: Int = 1000,
        backKey: BackKey? = null,
        books: Boolean = false,
        memory: Prefs = Prefs(),
        keys: PdfKeys? = null,
    ) {
        val core = if (books) {
            ScriptedCore(ScriptedStudy(cards(1)), library = library(), reader = reader, acervo = acervo)
        } else {
            ScriptedCore(ScriptedStudy(cards(1)), library = library(), reader = reader)
        }
        memory.chosen["acervo.folder"] = "/livros"
        show(core, width = width, memory = memory, backKey = backKey, pdfKeys = keys)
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
        waitForIdle()
    }

    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun ComposeUiTest.onPage(page: Int) =
        onNodeWithTag("reader-position").assertTextContains("Página $page de 3", substring = true)

    @Test
    fun eachTabKeepsItsPageAndZoom() = runComposeUiTest {
        openLibrary()
        read(1)
        click("reader-next")
        click("reader-zoom-in")
        click("reader-back")
        assertEquals(0, count("reader"))
        read(2)
        onPage(1)
        assertEquals(1, count("pdf-tab-1"))
        click("pdf-tab-0")
        onPage(2)
        onNodeWithTag("pdf-tab-0").assertIsSelected()
        val zoomed = reader.drawn.last { it.first == 2 }.second
        click("pdf-tab-1")
        onPage(1)
        click("pdf-tab-0")
        onPage(2)
        assertEquals(zoomed, reader.drawn.last { it.first == 2 }.second)
        // Asking again for one that is open goes to its tab.
        click("reader-back")
        read(1)
        onPage(2)
        assertEquals(0, count("pdf-tab-2"))
    }

    @Test
    fun closingGoesToTheNeighbourAndTheLastOneLeavesTheReader() = runComposeUiTest {
        openLibrary()
        read(1)
        click("reader-back")
        read(2)
        click("pdf-close-1")
        onNodeWithTag("pdf-tab-0").assertIsSelected()
        click("pdf-close-0")
        assertEquals(0, count("reader"))
        assertEquals(0, count("pdfs-open"))
    }

    @Test
    fun theListAtTheCornerGoesBackToAPdfAndClosesAll() = runComposeUiTest {
        openLibrary()
        read(1)
        click("reader-back")
        read(2)
        click("reader-back")
        onNodeWithTag("pdfs-open").assertTextContains("Abertos (2)")
        goTo(Section.HOJE)
        click("pdfs-open")
        assertEquals(2, onAllNodesWithText("Biologia · pág. 1 de 3", useUnmergedTree = true).fetchSemanticsNodes().size)
        click("pdfs-item-0")
        onNodeWithTag("pdf-tab-0").assertIsSelected()
        click("pdfs-open")
        click("pdfs-close-all")
        assertEquals(0, count("reader"))
        assertEquals(0, count("pdfs-open"))
    }

    @Test
    fun theBackKeyHidesTheReaderAndKeepsTheTab() = runComposeUiTest {
        val back = BackKey()
        openLibrary(backKey = back)
        read(1)
        runOnIdle { back.step?.invoke() }
        waitForIdle()
        assertEquals(0, count("reader"))
        assertEquals(1, count("pdfs-open"))
    }

    @Test
    fun aNarrowWindowShowsTheTitleAndTheListInPlaceOfTheTabs() = runComposeUiTest {
        openLibrary(width = 500)
        read(1)
        assertEquals(0, count("pdf-tab-0"))
        onNodeWithTag("pdf-title").assertTextContains("Apostila")
        onNodeWithTag("pdfs-open").assertTextContains("Abertos (1)")
    }

    @Test
    fun booksAndMaterialsShareTheTabsAndAMaterialTakesThePersonBackToItsWorkspace() = runComposeUiTest {
        openLibrary(width = 500, books = true)
        read(1)
        click("reader-back")
        click("back-to-workspaces")
        click("open-acervo")
        waitUntil(timeoutMillis = 5_000) { count("book-a") == 1 }
        click("book-a")
        waitUntil(timeoutMillis = 5_000) { count("reader") == 1 }
        onNodeWithTag("pdfs-open").assertTextContains("Abertos (2)")
        click("pdfs-open")
        click("pdfs-item-0")
        waitUntil(timeoutMillis = 5_000) { count("pdf-title") == 1 && count("reader") == 1 }
        onNodeWithTag("pdf-title").assertTextContains("Apostila")
        click("reader-back")
        // Inside the workspace of the material, in the library.
        assertEquals(1, count("open-material-1"))
    }

    @Test
    fun theZoomOfABookIsSavedWhileItIsStillOnScreen() = runComposeUiTest {
        openLibrary(width = 500, books = true)
        click("back-to-workspaces")
        click("open-acervo")
        waitUntil(timeoutMillis = 5_000) { count("book-a") == 1 }
        click("book-a")
        waitUntil(timeoutMillis = 5_000) { acervo.zooms.isNotEmpty() }
        click("reader-zoom-in")
        // The app may be killed without ever leaving the reader.
        waitUntil(timeoutMillis = 5_000) { acervo.zooms.last() != null }
    }

    @Test
    fun theListComesBackInTheNextRunWithPageAndZoomAndNothingOnScreen() {
        val memory = Prefs()
        runComposeUiTest {
            openLibrary(memory = memory)
            read(1)
            click("reader-next")
            click("reader-zoom-in")
            click("reader-back")
        }
        val zoomed = reader.drawn.last { it.first == 2 }.second
        // What the database remembers of a material is only its page.
        reader.lastPage = 2
        reader.opened.clear()
        runComposeUiTest {
            openLibrary(memory = memory)
            assertEquals(0, count("reader"))
            assertEquals(emptyList(), reader.opened)
            onNodeWithTag("pdfs-open").assertTextContains("Abertos (1)")
            click("pdfs-open")
            click("pdfs-item-0")
            onPage(2)
            assertEquals(zoomed, reader.drawn.last { it.first == 2 }.second)
        }
    }

    @Test
    fun aListThatCannotBeReadIsIgnored() = runComposeUiTest {
        openLibrary(memory = Prefs().apply { chosen["openPdfs#/data"] = "{ broken" })
        assertEquals(0, count("pdfs-open"))
    }

    @Test
    fun theKeysGoBetweenThePdfsAndCloseTheOneOnScreen() = runComposeUiTest {
        val keys = PdfKeys()
        openLibrary(keys = keys)
        assertFalse(keys.onKey(ctrl(Key.Tab)))
        read(1)
        click("reader-back")
        read(2)
        assertTrue(runOnIdle { keys.onKey(ctrl(Key.Tab)) })
        waitForIdle()
        onNodeWithTag("pdf-tab-0").assertIsSelected()
        runOnIdle { keys.onKey(ctrl(Key.Tab, shift = true)) }
        waitForIdle()
        onNodeWithTag("pdf-tab-1").assertIsSelected()
        assertTrue(runOnIdle { keys.onKey(ctrl(Key.W)) })
        waitForIdle()
        onNodeWithTag("pdfs-open").assertTextContains("Abertos (1)")
        click("reader-back")
        assertFalse(runOnIdle { keys.onKey(ctrl(Key.W)) })
        runOnIdle { keys.onKey(ctrl(Key.Tab)) }
        waitForIdle()
        assertEquals(1, count("reader"))
        assertFalse(keys.onKey(KeyEvent(Key.W, KeyEventType.KeyDown)))
    }

    private fun ctrl(key: Key, shift: Boolean = false) =
        KeyEvent(key, KeyEventType.KeyDown, isCtrlPressed = true, isShiftPressed = shift)

    @Test
    fun aTabClosesWithTheMiddleButtonAndOffersItsActionsWithTheRightOne() = runComposeUiTest {
        openLibrary()
        read(1)
        click("reader-back")
        read(2)
        onNodeWithTag("pdf-tab-0").performMouseInput { rightClick() }
        waitForIdle()
        onNodeWithTag("tab-close-all-0").assertExists()
        click("tab-close-0")
        assertEquals(0, count("pdf-tab-1"))
        onNodeWithTag("pdf-tab-0").performMouseInput { click(button = MouseButton.Tertiary) }
        waitForIdle()
        assertEquals(0, count("reader"))
    }
}
