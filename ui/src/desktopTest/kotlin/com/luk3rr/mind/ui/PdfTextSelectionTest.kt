/*
 * Filename: PdfTextSelectionTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.LayoutLine
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val A4_RATIO = 842f / 595f

/** A line of characters ten points wide that starts at x = 50. */
private fun line(text: String, y: Double) = LayoutLine(text, List(text.length + 1) { 50.0 + it * 10.0 }, y, 12.0)

private fun layout(vararg lines: LayoutLine) = PageLayout(595.0, 842.0, lines.toList(), false)

private val FIRST = layout(line("Primeira linha", 50.0), line("com a Função", 70.0), line("fim da primeira", 780.0))
private val SECOND = layout(line("começo da segunda", 50.0), line("meio", 70.0))

/** Choosing text on the pages with the mouse, with no button first and across pages. */
@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test for each gesture, with the steps they share
class PdfTextSelectionTest {
    private val reader = ScriptedReader(pages = 3).apply { layouts = mapOf(1 to FIRST, 2 to SECOND, 3 to layout()) }
    private val authoring = ScriptedAuthoring()

    private fun ComposeUiTest.open(continuous: Boolean = false, zoomOuts: Int = 0) {
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library(), authoring = authoring, reader = reader))
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("open-material-1").performScrollTo()
        onNodeWithTag("open-material-1").performClick()
        waitForIdle()
        if (continuous) {
            onNodeWithTag("reader-mode").performClick()
            onNodeWithTag("reader-mode-1").performClick()
            waitForIdle()
        }
        repeat(zoomOuts) {
            onNodeWithTag("reader-zoom-out").performClick()
            waitForIdle()
        }
    }

    /** A point of a page, given in points of it, as a position in the window. */
    private fun ComposeUiTest.on(page: Int, x: Double, y: Double): Offset {
        val tag = "reader-page-$page"
        val scale = onNodeWithTag(tag).fetchSemanticsNode().size.width / 595f
        return rootOf(tag) + Offset(x.toFloat() * scale, y.toFloat() * scale)
    }

    private fun ComposeUiTest.info() = onNodeWithTag("selection-info").fetchSemanticsNode()
        .config[SemanticsProperties.Text].joinToString("") { it.text }

    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test
    fun draggingOverTheTextSelectsItWithNoButtonFirst() = runComposeUiTest {
        open()
        Mouse(this).drag(on(1, 52.0, 56.0), on(1, 300.0, 76.0))
        assertEquals(2, count("reader-selected"), "a box for the first line and one for the part of the second")
        assertTrue(info().startsWith("2"), info())
    }

    @Test
    fun aClickClearsTheSelection() = runComposeUiTest {
        open()
        Mouse(this).drag(on(1, 52.0, 56.0), on(1, 200.0, 56.0))
        assertTrue(count("reader-selected") > 0)
        Mouse(this).click(on(1, 300.0, 300.0))
        assertEquals(0, count("reader-selected"))
        assertEquals(0, count("selection-panel"))
    }

    @Test
    fun aDoubleClickSelectsTheWordAndATripleClickTheLine() = runComposeUiTest {
        open()
        val mouse = Mouse(this)
        val onWord = on(1, 130.0, 76.0)
        mouse.click(onWord)
        mouse.click(onWord)
        assertEquals("6 caracteres · p. 1", info())
        mouse.click(onWord)
        assertEquals("12 caracteres · p. 1", info())
    }

    @Test
    fun shiftClickExtendsTheSelectionFromItsAnchor() = runComposeUiTest {
        open()
        Mouse(this).drag(on(1, 52.0, 56.0), on(1, 100.0, 56.0))
        assertEquals("5 caracteres · p. 1", info())
        // Below the bar that the first selection opened, which would take the click.
        Mouse(this, shift = true).click(on(1, 300.0, 300.0))
        assertTrue(info().startsWith("27 caracteres"), info())
    }

    @Test
    fun escapeLetsGoOfTheSelection() = runComposeUiTest {
        open()
        Mouse(this).drag(on(1, 52.0, 56.0), on(1, 200.0, 56.0))
        assertEquals(1, count("selection-panel"))
        onNodeWithTag("reader").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(0, count("selection-panel"))
        assertEquals(0, count("reader-selected"))
    }

    @Test
    fun aDragAcrossThePageBreakSelectsBothPagesAndTheBarSaysSo() = runComposeUiTest {
        open(continuous = true, zoomOuts = 2)
        Mouse(this).drag(on(1, 60.0, 782.0), on(2, 120.0, 56.0))
        assertEquals("p. 1 a 2", info().substringAfter("· "))
        assertTrue(count("reader-selected") >= 2)
        onNodeWithTag("selection-card").performClick()
        waitForIdle()
        onNodeWithTag("novo-save").assertExists()
    }

    @Test
    fun holdingThePointerAtTheEdgeScrollsAndTheSelectionFollowsIntoTheNextPage() = runComposeUiTest {
        open(continuous = true)
        val area = onNodeWithTag("reader-area").fetchSemanticsNode().boundsInRoot
        val mouse = Mouse(this)
        mouse.move(on(1, 60.0, 56.0))
        mouse.press(on(1, 60.0, 56.0))
        mainClock.autoAdvance = false
        mouse.move(Offset(area.center.x, area.bottom - 4f), pressed = true)
        mainClock.advanceTimeBy(2_500)
        mouse.release(Offset(area.center.x, area.bottom - 4f))
        mainClock.autoAdvance = true
        waitForIdle()
        assertTrue(info().substringAfter("· ").startsWith("p. 1 a "), info())
    }

    @Test
    fun inTheWayOfReadingByPageTheEdgeBringsTheNextPage() = runComposeUiTest {
        open()
        val area = onNodeWithTag("reader-area").fetchSemanticsNode().boundsInRoot
        val mouse = Mouse(this)
        mouse.move(on(1, 60.0, 56.0))
        mouse.press(on(1, 60.0, 56.0))
        mainClock.autoAdvance = false
        mouse.move(Offset(area.center.x, area.bottom - 4f), pressed = true)
        mainClock.advanceTimeBy(3_000)
        mouse.release(Offset(area.center.x, area.bottom - 4f))
        mainClock.autoAdvance = true
        waitForIdle()
        assertTrue(info().substringAfter("· ").startsWith("p. 1 a "), info())
    }

    @Test
    fun escapeInTheSearchFieldDoesNotLetGoOfTheSelection() = runComposeUiTest {
        open()
        Mouse(this).drag(on(1, 52.0, 56.0), on(1, 200.0, 56.0))
        onNodeWithTag("reader-query").performClick()
        onNodeWithTag("reader-query").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(1, count("selection-panel"))
    }

    @Test
    fun aPageWithoutTextSaysSoAndKeepsTheAreaAvailable() = runComposeUiTest {
        reader.layouts = mapOf(1 to layout())
        open()
        Mouse(this).click(on(1, 100.0, 100.0))
        onNodeWithTag("reader-no-text").assertTextContains("Alt + arrastar", substring = true)
        assertEquals(0, count("selection-panel"))
    }

    @Test
    fun aPassageOverTheLimitCannotBeSentToTheModel() = runComposeUiTest {
        // Three lines of three thousand narrow characters: more than the eight thousand the model accepts.
        fun narrow(letter: String, y: Double) =
            LayoutLine(letter.repeat(3000), List(3001) { 50.0 + it * 0.15 }, y, 12.0)
        reader.layouts = mapOf(1 to layout(narrow("x", 50.0), narrow("y", 70.0), narrow("z", 90.0)))
        open()
        Mouse(this).drag(on(1, 50.0, 56.0), on(1, 500.0, 96.0))
        onNodeWithTag("selection-too-long").assertExists()
        onNodeWithTag("selection-generate").assertIsNotEnabled()
        onNodeWithTag("selection-card").assertExists()
    }

    @Test
    fun theStripKeepsOnlyAHelpIconThatListsTheGesturesOnHover() = runComposeUiTest {
        open()
        onNodeWithTag("reader-position").assertTextEquals("Página 1 de 3")
        onNodeWithTag("reader-help").assertContentDescriptionEquals("Atalhos e gestos do leitor")
        onNodeWithText("Alt + arrastar").assertDoesNotExist()
        mainClock.autoAdvance = false
        onNodeWithTag("reader-help").performMouseInput { moveTo(center) }
        repeat(20) { mainClock.advanceTimeBy(100) }
        onNodeWithText("Alt + arrastar").assertExists()
        onNodeWithText("selecionar uma área").assertExists()
        onNodeWithText("Navegação").assertExists()
        repeat(100) { mainClock.advanceTimeBy(100) }
        onNodeWithText("Alt + arrastar").assertExists()
        onNodeWithTag("reader-position").performMouseInput { moveTo(center) }
        repeat(20) { mainClock.advanceTimeBy(100) }
        onNodeWithText("Alt + arrastar").assertDoesNotExist()
    }
}
