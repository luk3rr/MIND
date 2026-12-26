/*
 * Filename: ReadingModeTest.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.LayoutLine
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.ui.app.BackKey
import com.luk3rr.mind.ui.app.NAV_BAR_TAG
import com.luk3rr.mind.ui.app.NAV_RAIL_TAG
import com.luk3rr.mind.ui.app.PdfKeys
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The reading and focus modes: what leaves the screen, what stays and every way out. */
@Suppress("TooManyFunctions") // one test for each way in and out, with the steps they share
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class ReadingModeTest {
    private val reader = ScriptedReader()
    private val screens = mutableListOf<Boolean>()

    private fun ComposeUiTest.open(width: Int = 1000, backKey: BackKey? = null, keys: PdfKeys? = null) {
        show(
            ScriptedCore(ScriptedStudy(cards(1)), library = library(), reader = reader),
            width = width,
            backKey = backKey,
            pdfKeys = keys,
            fullscreen = { screens += it },
        )
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        read(1)
    }

    private fun ComposeUiTest.read(material: Int) {
        onNodeWithTag("open-material-$material").performScrollTo()
        click("open-material-$material")
        waitForIdle()
    }

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun ComposeUiTest.press(key: Key) {
        onNodeWithTag("reader").performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun ComposeUiTest.shiftF() {
        onNodeWithTag("reader").performKeyInput {
            keyDown(Key.ShiftLeft)
            pressKey(Key.F)
            keyUp(Key.ShiftLeft)
        }
        waitForIdle()
    }

    private fun ComposeUiTest.mouseOnPage() {
        onNodeWithTag("reader-area").performMouseInput { click(center) }
        waitForIdle()
    }

    private fun ComposeUiTest.tapOnPage() {
        onNodeWithTag("reader-area").performTouchInput { click(center) }
        waitForIdle()
    }

    private val chrome = listOf("reader-panel", "reader-prev", "reader-back", "reader-position", NAV_RAIL_TAG)

    @Test
    fun theButtonHidesTheControlsAndTheFloatingBarBringsThemBack() = runComposeUiTest {
        open()
        chrome.forEach { assertEquals(1, count(it), it) }
        val before = onNodeWithTag("reader-area").fetchSemanticsNode().size
        click("reading-enter")
        chrome.forEach { assertEquals(0, count(it), it) }
        val after = onNodeWithTag("reader-area").fetchSemanticsNode().size
        assertTrue(after.width > before.width && after.height > before.height, "$before -> $after")
        onNodeWithTag("reading-page").assertTextEquals("1 / 3")
        assertEquals(0, count("reading-bar"))
        mouseOnPage()
        assertEquals(1, count("reading-bar"))
        onNodeWithTag("pdfs-open").assertTextContains("Abertos (1)")
        click("reading-leave")
        chrome.forEach { assertEquals(1, count(it), it) }
        assertEquals(0, count("reading-page"))
        assertTrue(screens.isEmpty(), "the reading mode leaves the window as it is")
    }

    @Test
    fun aNarrowWindowHidesTheMenuAtTheBottomToo() = runComposeUiTest {
        open(width = 500)
        onNodeWithTag("reading-enter").assertTextContains("Leitura")
        click("reading-enter")
        assertEquals(0, count(NAV_BAR_TAG))
        assertEquals(0, count("pdfs-open"))
    }

    @Test
    fun aTapShowsAndHidesTheBarAndADoubleTapLeavesItAsItWas() = runComposeUiTest {
        open()
        click("reading-enter")
        tapOnPage()
        assertEquals(1, count("reading-bar"))
        mainClock.advanceTimeBy(500)
        tapOnPage()
        assertEquals(0, count("reading-bar"))
        mainClock.advanceTimeBy(500)
        onNodeWithTag("reader-area").performTouchInput {
            click(center)
            advanceEventTime(80)
            click(center)
        }
        waitForIdle()
        assertEquals(0, count("reading-bar"))
    }

    @Test
    fun scrollingAFingerDoesNotBringTheBar() = runComposeUiTest {
        open()
        click("reading-enter")
        onNodeWithTag("reader-area").performTouchInput { swipe(center, center.copy(y = center.y - 200f)) }
        waitForIdle()
        assertEquals(0, count("reading-bar"))
    }

    @Test
    fun fEntersAndLeavesAndShiftFTakesTheWholeScreen() = runComposeUiTest {
        open()
        press(Key.F)
        assertEquals(1, count("reading-page"))
        press(Key.F)
        assertEquals(0, count("reading-page"))
        shiftF()
        assertEquals(1, count("reading-page"))
        assertEquals(listOf(true), screens)
        shiftF()
        assertEquals(listOf(true, false), screens)
        assertEquals(1, count("reading-page"))
        mouseOnPage()
        click("reading-focus")
        onNodeWithTag("reading-focus").assertTextContains("Foco: ligado")
        press(Key.Escape)
        assertEquals(0, count("reading-page"))
        assertEquals(listOf(true, false, true, false), screens)
    }

    @Test
    fun theBackKeyLeavesTheModeBeforeItClosesTheReader() = runComposeUiTest {
        val back = BackKey()
        open(backKey = back)
        click("reading-enter")
        runOnIdle { back.step?.invoke() }
        waitForIdle()
        assertEquals(0, count("reading-page"))
        assertEquals(1, count("reader"))
        runOnIdle { back.step?.invoke() }
        waitForIdle()
        assertEquals(0, count("reader"))
        // The step of the shell is still there for what comes after.
        assertTrue(back.step != null)
    }

    @Test
    fun selectingTextHidesTheBarAndEscLetsItGoBeforeLeavingTheMode() = runComposeUiTest {
        val line = LayoutLine("Primeira", List(9) { 50.0 + it * 20.0 }, 50.0, 12.0)
        reader.layouts = mapOf(1 to PageLayout(595.0, 842.0, listOf(line), false))
        open()
        click("reading-enter")
        mouseOnPage()
        assertEquals(1, count("reading-bar"))
        mainClock.advanceTimeBy(500)
        mouseOnPage()
        assertEquals(0, count("reading-bar"))
        mainClock.advanceTimeBy(500)
        mouseOnPage()
        mainClock.advanceTimeBy(500)
        onNodeWithTag("reader-page-1").performMouseInput {
            val scale = width / 595f
            doubleClick(Offset(100f * scale, 56f * scale))
        }
        waitForIdle()
        assertEquals(1, count("selection-info"))
        assertEquals(0, count("reading-bar"))
        press(Key.Escape)
        assertEquals(0, count("selection-info"))
        assertEquals(1, count("reading-page"))
        press(Key.Escape)
        assertEquals(0, count("reading-page"))
    }

    @Test
    fun leavingWhileThePageFieldOfTheBarHasTheFocusGivesTheKeysBack() = runComposeUiTest {
        val back = BackKey()
        open(backKey = back)
        click("reading-enter")
        mouseOnPage()
        click("reader-page-field")
        runOnIdle { back.step?.invoke() }
        waitForIdle()
        assertEquals(0, count("reading-page"))
        press(Key.F)
        assertEquals(1, count("reading-page"))
    }

    @Test
    fun theSlashLeavesTheModeForTheSearch() = runComposeUiTest {
        open()
        press(Key.F)
        press(Key.Slash)
        assertEquals(0, count("reading-page"))
        onNodeWithTag("reader-query").assertIsFocused()
    }

    @Test
    fun anotherPdfKeepsTheModeAndTheLastOneClosedEndsIt() = runComposeUiTest {
        val keys = PdfKeys()
        open(keys = keys)
        click("reader-back")
        read(2)
        press(Key.F)
        runOnIdle { keys.step?.invoke(1) }
        waitForIdle()
        assertEquals(1, count("reading-page"))
        assertEquals(0, count("reader-panel"))
        runOnIdle { keys.close?.invoke() }
        waitForIdle()
        assertEquals(1, count("reading-page"))
        runOnIdle { keys.close?.invoke() }
        waitForIdle()
        assertEquals(0, count("reader"))
        assertEquals(1, count(NAV_RAIL_TAG))
        // Nothing is remembered: the next PDF opens with its controls.
        read(1)
        assertEquals(1, count("reader-panel"))
    }
}
