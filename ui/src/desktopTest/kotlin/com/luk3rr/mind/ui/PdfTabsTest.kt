/*
 * Filename: PdfTabsTest.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.BackKey
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

/** Several PDFs open at once: the tabs, the list at the top right corner and what each one keeps. */
@OptIn(ExperimentalTestApi::class)
class PdfTabsTest {
    private val reader = ScriptedReader()
    private val acervo = ScriptedAcervo(mutableListOf(book("a", "Cálculo")))

    private fun ComposeUiTest.openLibrary(width: Int = 1000, backKey: BackKey? = null, books: Boolean = false) {
        val core = if (books) {
            ScriptedCore(ScriptedStudy(cards(1)), library = library(), reader = reader, acervo = acervo)
        } else {
            ScriptedCore(ScriptedStudy(cards(1)), library = library(), reader = reader)
        }
        val memory = Prefs().apply { chosen["acervo.folder"] = "/livros" }
        show(core, width = width, memory = memory, backKey = backKey)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
    }

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.read(material: Int) {
        onNodeWithTag("read-$material").performScrollTo()
        click("read-$material")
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
        assertEquals(1, count("read-1"))
    }
}
