/*
 * Filename: InkReaderTest.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.scene.ComposeScenePointer
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.ink.InkKind
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val STEP = 20L

/** Drawing over the pages of the reader with the mouse and the pen. */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class InkReaderTest {
    private var clock = 9_000_000L
    private val core = ScriptedCore(
        ScriptedStudy(cards(1)),
        library = library(),
        authoring = ScriptedAuthoring(),
        reader = ScriptedReader(pages = 3),
    )

    private fun ComposeUiTest.open() {
        show(core)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("open-material-1").performScrollTo()
        onNodeWithTag("open-material-1").performClick()
        waitForIdle()
    }

    /** A point of the first page, given in points of it, as a position in the window. */
    private fun ComposeUiTest.on(x: Float, y: Float): Offset {
        val scale = onNodeWithTag("reader-page-1").fetchSemanticsNode().size.width / 595f
        return rootOf("reader-page-1") + Offset(x * scale, y * scale)
    }

    private fun ComposeUiTest.drag(
        type: PointerType,
        from: Offset,
        to: Offset,
        secondary: Boolean = false,
        penButton: Boolean = false,
    ) {
        val scene = (this as SkikoComposeUiTest).scene
        val button = if (secondary) PointerButton.Secondary else PointerButton.Primary
        // A pen that only touches the screen presses no button; its side button comes as the primary one.
        val primary = !secondary && (type == PointerType.Mouse || penButton)
        val down = PointerButtons(isPrimaryPressed = primary, isSecondaryPressed = secondary)
        fun send(event: PointerEventType, at: Offset, buttons: PointerButtons) {
            clock += STEP
            if (type == PointerType.Mouse) {
                scene.sendPointerEvent(event, at, timeMillis = clock, type = type, buttons = buttons, button = button)
            } else {
                // A pen is down with no button pressed, which the call for one pointer cannot say.
                val down = event != PointerEventType.Release
                val pointer = ComposeScenePointer(PointerId(1), at, down, type)
                scene.sendPointerEvent(event, listOf(pointer), buttons = buttons, timeMillis = clock)
            }
        }
        waitForIdle()
        send(PointerEventType.Press, from, down)
        send(PointerEventType.Move, (from + to) / 2f, down)
        send(PointerEventType.Move, to, down)
        send(PointerEventType.Release, to, PointerButtons())
        waitForIdle()
    }

    private fun ComposeUiTest.tap(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test
    fun theMouseAndThePenDrawOnlyWhileWritingAndTheirButtonErases() = runComposeUiTest {
        open()
        drag(PointerType.Stylus, on(100f, 100f), on(300f, 100f))
        assertEquals(0, core.ink.marks().size)
        assertEquals(0, count("ink-bar"))

        tap("reader-write")
        assertEquals(1, count("ink-bar"))
        drag(PointerType.Mouse, on(100f, 100f), on(300f, 100f))
        drag(PointerType.Stylus, on(100f, 200f), on(300f, 200f))
        assertEquals(2, core.ink.marks().size)
        val first = core.ink.marks().first().shape
        assertEquals(InkKind.PEN, first.kind)
        assertTrue(first.points[0] in 98f..102f && first.points[first.points.size - 2] in 298f..302f, "$first")

        drag(PointerType.Mouse, on(200f, 80f), on(200f, 120f), secondary = true)
        assertEquals(1, core.ink.marks().size)
        drag(PointerType.Eraser, on(200f, 180f), on(200f, 220f))
        assertEquals(0, core.ink.marks().size)
        // The tool in hand is still the pen.
        drag(PointerType.Stylus, on(100f, 300f), on(300f, 300f))
        assertEquals(1, core.ink.marks().size)
        tap("ink-undo")
        assertEquals(0, core.ink.marks().size)
        drag(PointerType.Stylus, on(100f, 300f), on(300f, 300f))
        drag(PointerType.Stylus, on(200f, 280f), on(200f, 320f), penButton = true)
        assertEquals(0, core.ink.marks().size)
    }

    @Test
    fun theKeysStartAndEndTheWritingAndUndo() = runComposeUiTest {
        open()
        onNodeWithTag("reader").performKeyInput { pressKey(Key.A) }
        waitForIdle()
        assertEquals(1, count("ink-bar"))
        drag(PointerType.Mouse, on(100f, 100f), on(300f, 100f))
        tap("ink-rectangle")
        drag(PointerType.Mouse, on(100f, 200f), on(300f, 300f))
        assertEquals(listOf(InkKind.PEN, InkKind.RECTANGLE), core.ink.marks().map { it.shape.kind })
        tap("ink-clear")
        assertEquals(0, core.ink.marks().size)
        tap("ink-undo")
        assertEquals(2, core.ink.marks().size)
        onNodeWithTag("reader").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(0, count("ink-bar"))
    }

    private fun ComposeUiTest.tapOnPage() {
        // Far enough from the last tap for this one not to be the second of a double tap.
        mainClock.advanceTimeBy(500)
        onNodeWithTag("reader-area").performTouchInput { click(center) }
        waitForIdle()
    }

    @Test
    fun inTheReadingModeTheWayToWriteComesAndGoesWithTheBarAtTheTop() = runComposeUiTest {
        open()
        tap("reading-enter")
        assertEquals(0, count("ink-bar"))
        tapOnPage()
        assertEquals(1, count("reading-bar"))
        assertEquals(1, count("ink-write"))
        tapOnPage()
        assertEquals(0, count("reading-bar"))
        assertEquals(0, count("ink-bar"))

        tapOnPage()
        tap("ink-write")
        // While writing the tools stay, whatever happens to the bar at the top.
        tapOnPage()
        assertEquals(0, count("reading-bar"))
        assertEquals(1, count("ink-pen"))
        tap("ink-write")
        assertEquals(0, count("ink-bar"))

        tapOnPage()
        tap("ink-write")
        assertEquals(1, count("ink-pen"))
        drag(PointerType.Stylus, on(100f, 100f), on(300f, 100f))
        assertEquals(1, core.ink.marks().size)
    }
}
