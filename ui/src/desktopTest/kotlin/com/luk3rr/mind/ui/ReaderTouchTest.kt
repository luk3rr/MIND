/*
 * Filename: ReaderTouchTest.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.LayoutLine
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A line of characters ten points wide that starts at x = 50. */
private fun line(text: String, y: Double) = LayoutLine(text, List(text.length + 1) { 50.0 + it * 10.0 }, y, 12.0)

private fun layout(vararg lines: LayoutLine) = PageLayout(595.0, 842.0, lines.toList(), false)

/** Long enough for a few frames. */
private const val FRAMES = 100L

/** Longer than a press must last to be a hold. */
private const val HELD = 1_000L

private val FIRST = layout(line("Primeira linha", 50.0), line("com a Função", 70.0))

/** What fingers and the pen do over the pages of the reader. */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
@Suppress("TooManyFunctions") // one test for each gesture, with the steps they share
class ReaderTouchTest {
    private var clock = 5_000_000L

    private val reader = ScriptedReader(pages = 3).apply { layouts = mapOf(1 to FIRST, 2 to FIRST, 3 to layout()) }

    private fun ComposeUiTest.open() {
        show(
            ScriptedCore(
                ScriptedStudy(cards(1)),
                library = library(),
                authoring = ScriptedAuthoring(),
                reader = reader,
            ),
            keyboardHints = false,
        )
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("open-material-1").performScrollTo()
        onNodeWithTag("open-material-1").performClick()
        waitForIdle()
    }

    /** A point of a page, given in points of it, as a position in the window. */
    private fun ComposeUiTest.on(page: Int, x: Double, y: Double): Offset {
        val tag = "reader-page-$page"
        val scale = onNodeWithTag(tag).fetchSemanticsNode().size.width / 595f
        return rootOf(tag) + Offset(x.toFloat() * scale, y.toFloat() * scale)
    }

    private fun ComposeUiTest.finger(gesture: TouchInjectionScope.() -> Unit) {
        onRoot().performTouchInput(gesture)
        waitForIdle()
    }

    /**
     * A finger or the pen that stays down along [path]. The app is not idle while a selection is being made (it
     * watches the edges at every frame) and the test input of the library waits for it, so the events go to the scene.
     */
    private fun ComposeUiTest.pointer(type: PointerType, path: List<Offset>, held: Long = FRAMES) {
        val scene = (this as SkikoComposeUiTest).scene
        fun send(event: PointerEventType, at: Offset) {
            clock += FRAMES
            scene.sendPointerEvent(event, at, timeMillis = clock, type = type)
        }
        waitForIdle()
        send(PointerEventType.Press, path.first())
        clock += held
        mainClock.advanceTimeBy(held)
        path.drop(1).forEach {
            send(PointerEventType.Move, it)
            mainClock.advanceTimeBy(FRAMES)
        }
        send(PointerEventType.Release, path.last())
        waitForIdle()
    }

    private fun ComposeUiTest.hold(at: Offset, drag: Offset? = null) =
        pointer(PointerType.Touch, listOfNotNull(at, drag), held = HELD)

    private fun ComposeUiTest.text(tag: String) =
        onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun ComposeUiTest.zoom() = text("reader-zoom").removeSuffix("%").toInt()

    @Test
    fun holdingAFingerOnAWordSelectsItWithGripsAtItsEnds() = runComposeUiTest {
        open()
        hold(on(1, 165.0, 56.0))
        assertTrue(text("selection-info").startsWith("5 caracteres"), text("selection-info"))
        assertEquals(1, count("reader-handle-start"))
        assertEquals(1, count("reader-handle-end"))
    }

    @Test
    fun aGripMovesItsEndOfTheSelection() = runComposeUiTest {
        open()
        hold(on(1, 165.0, 56.0))
        val grip = onNodeWithTag("reader-handle-start").fetchSemanticsNode().boundsInRoot.center
        val to = on(1, 52.0, 56.0)
        val lift = on(1, 140.0, 56.0) - grip
        pointer(PointerType.Touch, listOf(grip, to - lift))
        assertTrue(text("selection-info").startsWith("14 caracteres"), text("selection-info"))
    }

    @Test
    fun aTapLetsTheSelectionGo() = runComposeUiTest {
        open()
        hold(on(1, 165.0, 56.0))
        finger { click(on(1, 400.0, 400.0)) }
        assertEquals(0, count("reader-selected"))
        assertEquals(0, count("reader-handle-end"))
    }

    @Test
    fun aFingerDraggingScrollsAndSelectsNothing() = runComposeUiTest {
        open()
        val before = rootOf("reader-page-1")
        finger { swipe(on(1, 100.0, 400.0), on(1, 100.0, 100.0)) }
        assertTrue(rootOf("reader-page-1").y < before.y, "the page moved up")
        assertEquals(0, count("reader-selected"))
    }

    @Test
    fun twoTapsFitThePageToTheWidth() = runComposeUiTest {
        open()
        val fitted = zoom()
        onNodeWithTag("reader-zoom-out").performClick()
        waitForIdle()
        assertTrue(zoom() < fitted)
        val at = on(1, 300.0, 300.0)
        finger {
            click(at)
            advanceEventTime(80)
            click(at)
        }
        assertEquals(fitted, zoom())
    }

    @Test
    fun twoFingersZoomThePages() = runComposeUiTest {
        open()
        onNodeWithTag("reader-zoom-out").performClick()
        onNodeWithTag("reader-zoom-out").performClick()
        waitForIdle()
        val before = zoom()
        val middle = on(1, 297.0, 200.0)
        finger {
            pinch(
                middle - Offset(40f, 0f),
                middle - Offset(80f, 0f),
                middle + Offset(40f, 0f),
                middle + Offset(80f, 0f),
            )
        }
        assertTrue(zoom() in before * 17 / 10..before * 21 / 10, "$before -> ${zoom()}")
        assertEquals(0, count("reader-selected"))
    }

    @Test
    fun swipingAPageThatFitsTheWidthTurnsIt() = runComposeUiTest {
        open()
        finger { swipe(on(1, 450.0, 300.0), on(1, 100.0, 310.0)) }
        onNodeWithTag("reader-position").assertTextEquals("Página 2 de 3")
        finger { swipe(on(2, 100.0, 300.0), on(2, 450.0, 290.0)) }
        onNodeWithTag("reader-position").assertTextEquals("Página 1 de 3")
    }

    @Test
    fun swipingAnEnlargedPageMovesItInstead() = runComposeUiTest {
        open()
        onNodeWithTag("reader-zoom-in").performClick()
        waitForIdle()
        val before = rootOf("reader-page-1")
        finger { swipe(on(1, 300.0, 100.0), on(1, 100.0, 100.0)) }
        onNodeWithTag("reader-position").assertTextEquals("Página 1 de 3")
        assertTrue(rootOf("reader-page-1").x < before.x, "the page moved aside")
    }

    @Test
    fun holdingBesideTheTextDrawsAnAreaToCut() = runComposeUiTest {
        open()
        hold(on(1, 300.0, 200.0), drag = on(1, 450.0, 300.0))
        assertEquals(1, count("reader-picked"))
        onNodeWithTag("selection-info").assertTextContains("área · p. 1")
    }

    @Test
    fun aPageThatIsAPictureSaysHowToMarkAnArea() = runComposeUiTest {
        reader.lastPage = 3
        open()
        hold(on(3, 300.0, 200.0))
        onNodeWithTag("reader-no-text").assertTextContains("Segurar e arrastar", substring = true)
    }

    @Test
    fun thePenDraggingScrollsAsAFingerDoesAndHoldingItSelects() = runComposeUiTest {
        open()
        val before = rootOf("reader-page-1")
        pointer(PointerType.Stylus, listOf(on(1, 100.0, 400.0), on(1, 100.0, 250.0), on(1, 100.0, 100.0)))
        assertTrue(rootOf("reader-page-1").y < before.y, "the page moved up")
        assertEquals(0, count("reader-selected"))
        onNodeWithTag("reader").performKeyInput { pressKey(Key.K) }
        waitForIdle()
        pointer(PointerType.Stylus, listOf(on(1, 165.0, 56.0)), held = HELD)
        assertTrue(text("selection-info").startsWith("5 caracteres"), text("selection-info"))
    }
}
