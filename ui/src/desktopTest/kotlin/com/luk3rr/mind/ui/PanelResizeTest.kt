/*
 * Filename: PanelResizeTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.width
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.Section
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val KEY = "reader-panel-width"
private const val FAR = 2000f

/** The edge of the side panel and the miniatures of its list of pages, on a computer, a tablet and a phone. */
@Suppress("TooManyFunctions") // one test for each thing the person does with the panel
@OptIn(ExperimentalTestApi::class)
class PanelResizeTest {
    private val reader = ScriptedReader(pages = 40)
    private val library = library()
    private val prefs = Prefs()

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.read(width: Int = 1000) {
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library, reader = reader), width, memory = prefs)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("open-material-${library.materials[0].id}").performScrollTo()
        click("open-material-${library.materials[0].id}")
        if (onAllNodesWithTag("reader-side").fetchSemanticsNodes().isEmpty()) {
            if (onAllNodesWithTag("reader-menu").fetchSemanticsNodes().isNotEmpty()) click("reader-menu")
            click("reader-panel")
        }
    }

    private fun ComposeUiTest.widthOf(tag: String) = onNodeWithTag(tag).getBoundsInRoot().width.value

    private fun ComposeUiTest.drag(by: Float, tag: String = "reader-panel-resize") {
        onNodeWithTag(tag).performTouchInput { swipe(center, center + Offset(by * density, 0f)) }
        waitForIdle()
    }

    private fun near(expected: Float, actual: Float) =
        assertTrue(abs(expected - actual) <= 1.5f, "expected about $expected, was $actual")

    private fun draggedWithin(width: Int, most: (Float) -> Float) = runComposeUiTest {
        read(width)
        val start = widthOf("reader-side")
        drag(-FAR)
        near(minOf(200f, start), widthOf("reader-side"))
        drag(FAR)
        val widest = widthOf("reader-side")
        near(most(widthOf("reader")), widest)
        near(widest, prefs.chosen.getValue(KEY).toFloat())
        onNodeWithTag("reader-panel-resize").performTouchInput { doubleClick() }
        waitForIdle()
        near(start, widthOf("reader-side"))
        assertEquals(null, prefs.chosen[KEY])
    }

    @Test
    fun onAComputer() = draggedWithin(1000) { room -> minOf(600f, room / 2) }

    @Test
    fun onATablet() = draggedWithin(800) { room -> minOf(600f, room / 2) }

    @Test
    fun onAPhoneTheDrawerLeavesRoomToCloseIt() = runComposeUiTest {
        read(380)
        near(230f, widthOf("reader-side"))
        drag(FAR)
        val widest = widthOf("reader-side")
        assertTrue(widest > 230f && widest < widthOf("reader") - 40f, "was $widest")
        // The handle and what is past it are still on screen.
        onNodeWithTag("reader-panel-resize").assertExists()
        drag(-FAR)
        near(200f, widthOf("reader-side"))
    }

    @Test
    fun theWidthChosenIsRememberedAndShownWithinTheWindow() = runComposeUiTest {
        prefs.chosen[KEY] = "900.0"
        read()
        near(minOf(600f, widthOf("reader") / 2), widthOf("reader-side"))
        // A narrower window does not lose what was chosen.
        assertEquals("900.0", prefs.chosen[KEY])
    }

    @Test
    fun theArrowsAndEnterMoveTheEdge() = runComposeUiTest {
        read()
        val handle = onNodeWithTag("reader-panel-resize")
        handle.performSemanticsAction(SemanticsActions.RequestFocus)
        handle.performKeyInput { pressKey(Key.DirectionRight) }
        waitForIdle()
        near(254f, widthOf("reader-side"))
        handle.performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        near(230f, widthOf("reader-side"))
        // The keys of the edge do not turn pages.
        onNodeWithTag("reader-position").assertExists()
        onNodeWithTag("reader-page-link-1").assertIsSelected()
    }

    @Test
    fun theMiniaturesFollowTheWidthAndTheBarCrossesThem() = runComposeUiTest {
        read()
        click("reader-tab-pages")
        mainClock.advanceTimeBy(500)
        waitForIdle()
        onNodeWithTag("reader-miniature-1", useUnmergedTree = true).assertExists()
        val narrow = widthOf("reader-page-link-1")
        drag(40f)
        assertTrue(widthOf("reader-page-link-1") > narrow)
        onNodeWithTag("reader-page-scroller").performTouchInput { swipe(topCenter, bottomCenter) }
        waitForIdle()
        onNodeWithTag("reader-page-link-40").assertExists()
        click("reader-page-link-40")
        onNodeWithTag("reader-page-link-40").assertIsSelected()
    }

    @Test
    fun theCollectionsPanelHasAWidthOfItsOwn() = runComposeUiTest {
        setContent {
            AttachBack()
            MindApp({ ScriptedCore(ScriptedStudy(cards(1))) }, "/data", { NOW }, { 0 }, memory = prefs)
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
        drag(FAR, "collections-panel-resize")
        assertTrue(prefs.chosen.getValue("collections-panel-width").toFloat() > 230f)
        assertEquals(null, prefs.chosen[KEY])
    }
}
