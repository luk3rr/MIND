/*
 * Filename: ReaderKeysTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The adjustments to the reader of item 51: holding j or k, the `/` key, the focus after a click and the zoom. */
@Suppress("TooManyFunctions") // one test for each adjustment, with what they share
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class ReaderKeysTest {
    private val reader = ScriptedReader()
    private val library = library()

    private fun ComposeUiTest.read(continuous: Boolean = false) {
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library, reader = reader))
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("open-material-${library.materials[0].id}").performScrollTo()
        onNodeWithTag("open-material-${library.materials[0].id}").performClick()
        waitForIdle()
        if (continuous) {
            onNodeWithTag("reader-mode").performClick()
            onNodeWithTag("reader-mode-1").performClick()
            waitForIdle()
        }
    }

    /** How far the first page is scrolled into, in pixels. */
    private fun ComposeUiTest.scrolled() = onNodeWithTag("reader-area").fetchSemanticsNode().positionInRoot.y -
        onNodeWithTag("reader-page-1").fetchSemanticsNode().positionInRoot.y

    private fun ComposeUiTest.pageHeight() = onNodeWithTag("reader-page-1").fetchSemanticsNode().size.height.toFloat()

    private fun ComposeUiTest.typed() =
        onNodeWithTag("reader-query").fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    /** The character the system types after the key went down: what a text field writes into itself. */
    private fun ComposeUiTest.typedChar(char: Char) {
        val awt = java.awt.event.KeyEvent(
            java.awt.Canvas(),
            java.awt.event.KeyEvent.KEY_TYPED,
            0L,
            0,
            java.awt.event.KeyEvent.VK_UNDEFINED,
            char,
        )
        // Compose turns the event of the window into its own with a function of its own that is not public.
        val convert = Class.forName("androidx.compose.ui.input.key.KeyEvent_desktopKt")
            .getDeclaredMethod("toComposeEvent", java.awt.event.KeyEvent::class.java)
        (this as SkikoComposeUiTest).scene.sendKeyEvent(KeyEvent(checkNotNull(convert.invoke(null, awt))))
        waitForIdle()
    }

    @Test
    fun holdingJScrollsSteadilyWithoutRestartingAndAShortTapIsOneStep() = runComposeUiTest {
        read(continuous = true)
        val start = scrolled()
        mainClock.autoAdvance = false
        val density = density.density
        onNodeWithTag("reader").performKeyInput { keyDown(Key.J) }
        val samples = mutableListOf<Float>()
        repeat(8) {
            // The key repeats of the system arrive while the key is down; they must not restart anything.
            (this as SkikoComposeUiTest).scene.sendKeyEvent(KeyEvent(Key.J, KeyEventType.KeyDown))
            mainClock.advanceTimeBy(40)
            samples += scrolled() - start
        }
        onNodeWithTag("reader").performKeyInput { keyUp(Key.J) }
        mainClock.advanceTimeBy(500)
        val deltas = (listOf(0f) + samples).zipWithNext { a, b -> b - a }
        val steady = deltas.drop(1).dropLast(1)
        assertTrue(samples.last() > 2 * KEY_STEP * density, "a held key scrolls far beyond one step: ${samples.last()}")
        assertTrue(
            steady.all { it > 0.8f * steady.average() && it < 1.2f * steady.average() },
            "the same distance on every interval, no restarts: $deltas",
        )
        val stopped = scrolled()
        // Let go, it stops where it is: at most the frame that was already on its way, not another step.
        assertTrue(stopped - start - samples.last() < 0.05f * KEY_SPEED * density, "it kept going after the release")
        mainClock.advanceTimeBy(500)
        assertEquals(stopped, scrolled(), 0.5f)
        // A tap is one step.
        val before = scrolled()
        onNodeWithTag("reader").performKeyInput { pressKey(Key.K) }
        mainClock.advanceTimeBy(1_000)
        assertEquals(KEY_STEP * density, before - scrolled(), 2f)
    }

    @Test
    fun slashOnlyFocusesTheSearchWithoutWritingTheSlash() = runComposeUiTest {
        read()
        onNodeWithTag("reader").performKeyInput { keyDown(Key.Slash) }
        typedChar('/')
        onNodeWithTag("reader").performKeyInput { keyUp(Key.Slash) }
        waitForIdle()
        onNodeWithTag("reader-query").assertIsFocused()
        assertEquals("", typed())
        // A slash typed afterwards is just text.
        typedChar('/')
        assertEquals("/", typed())
    }

    @Test
    fun clickingThePdfLeavesTheSearchAndTheKeysWorkAgain() = runComposeUiTest {
        read(continuous = true)
        onNodeWithTag("reader-query").performClick()
        onNodeWithTag("reader-query").assertIsFocused()
        val before = scrolled()
        onNodeWithTag("reader-area").performMouseInput { click(Offset(40f, 40f)) }
        waitForIdle()
        onNodeWithTag("reader-query").assertIsNotFocused()
        onNodeWithTag("reader").performKeyInput { pressKey(Key.J) }
        mainClock.advanceTimeBy(1_000)
        assertTrue(scrolled() > before, "j scrolls after the click")
        assertEquals("", typed())
    }

    @Test
    fun clickingOtherPartsOfTheReaderAlsoLeavesTheSearch() = runComposeUiTest {
        read()
        onNodeWithTag("reader-query").performClick()
        onNodeWithTag("reader-query").performTextInput("abc")
        onNodeWithTag("reader-fit").performClick()
        onNodeWithTag("reader-query").assertIsNotFocused()
        onNodeWithTag("reader").assertIsFocused()
    }

    @Test
    fun escLeavesTheSearchAndGivesTheFocusBackToTheReader() = runComposeUiTest {
        read()
        onNodeWithTag("reader-query").performClick()
        onNodeWithTag("reader-query").performTextInput("abc")
        onNodeWithTag("reader-query").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("reader-query").assertIsNotFocused()
        onNodeWithTag("reader").assertIsFocused()
        assertEquals("abc", typed())
    }

    private fun ComposeUiTest.zoomKeepsThePointOnEveryFrame(zoomIn: () -> Unit) {
        val area = onNodeWithTag("reader-area").fetchSemanticsNode().positionInRoot.y
        // Zoomed in first, so that there is something to scroll in the single page too.
        repeat(2) { onNodeWithTag("reader-zoom-in").performClick() }
        waitForIdle()
        onNodeWithTag("reader").performKeyInput { pressKey(Key.J) }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        val offset = scrolled()
        val height = pageHeight()
        assertTrue(offset > 0f, "scrolled into the page")
        mainClock.autoAdvance = false
        zoomIn()
        val frames = mutableListOf<Pair<Float, Float>>()
        repeat(6) {
            mainClock.advanceTimeByFrame()
            frames += pageHeight() to scrolled()
        }
        val grown = frames.last().first
        assertTrue(grown > height, "the zoom grew the page")
        // The same point of the page stays where it was: the scroll grows in the same proportion as the page.
        frames.forEach { (shownHeight, shownOffset) ->
            assertEquals(
                offset * shownHeight / height,
                shownOffset,
                2f,
                "a frame with the page $shownHeight tall: $frames",
            )
        }
        assertEquals(area, onNodeWithTag("reader-area").fetchSemanticsNode().positionInRoot.y, 0.5f)
    }

    @Test
    fun theZoomKeepsThePointOnEveryFrameInTheSinglePage() = runComposeUiTest {
        read()
        zoomKeepsThePointOnEveryFrame { onNodeWithTag("reader-zoom-in").performClick() }
    }

    @Test
    fun theZoomKeepsThePointOnEveryFrameInTheContinuousMode() = runComposeUiTest {
        read(continuous = true)
        zoomKeepsThePointOnEveryFrame { onNodeWithTag("reader-zoom-in").performClick() }
    }

    @Test
    fun theWheelWithCtrlInSequenceKeepsThePointOnEveryFrame() = runComposeUiTest {
        read()
        zoomKeepsThePointOnEveryFrame {
            // Three turns of the wheel with Ctrl down, one after the other, without a frame in between.
            val at = onNodeWithTag("reader-area").fetchSemanticsNode().boundsInRoot.center
            repeat(3) {
                (this as SkikoComposeUiTest).scene.sendPointerEvent(
                    PointerEventType.Scroll,
                    at,
                    scrollDelta = Offset(0f, -1f),
                    keyboardModifiers = PointerKeyboardModifiers(isCtrlPressed = true),
                )
            }
        }
    }

    private companion object {
        const val KEY_STEP = 120f
        const val KEY_SPEED = 900f
    }
}
