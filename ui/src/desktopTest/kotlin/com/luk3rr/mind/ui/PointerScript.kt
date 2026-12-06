/*
 * Filename: PointerScript.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onNodeWithTag

/** The position of a node in the window, to aim the pointer at a place of it. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.rootOf(tag: String): Offset = onNodeWithTag(tag).fetchSemanticsNode().positionInRoot

/** The mouse with the modifier keys that a gesture holds, which the test input of the library cannot do. */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
internal class Mouse(
    private val test: ComposeUiTest,
    private val alt: Boolean = false,
    private val shift: Boolean = false,
) {
    private val scene get() = (test as SkikoComposeUiTest).scene
    private val modifiers get() = PointerKeyboardModifiers(isAltPressed = alt, isShiftPressed = shift)
    private val down = PointerButtons(isPrimaryPressed = true)

    fun move(to: Offset, pressed: Boolean = false) {
        clock += STEP
        scene.sendPointerEvent(
            PointerEventType.Move,
            to,
            timeMillis = clock,
            buttons = if (pressed) down else null,
            keyboardModifiers = modifiers,
        )
    }

    fun press(at: Offset) {
        clock += STEP
        scene.sendPointerEvent(
            PointerEventType.Press,
            at,
            timeMillis = clock,
            buttons = down,
            keyboardModifiers = modifiers,
            button = PointerButton.Primary,
        )
    }

    fun release(at: Offset) {
        clock += STEP
        scene.sendPointerEvent(
            PointerEventType.Release,
            at,
            timeMillis = clock,
            keyboardModifiers = modifiers,
            button = PointerButton.Primary,
        )
        test.waitForIdle()
    }

    /** Drags from one place to another with a stop in the middle. */
    fun drag(from: Offset, to: Offset) {
        move(from)
        press(from)
        move((from + to) / 2f, pressed = true)
        move(to, pressed = true)
        release(to)
    }

    fun click(at: Offset) {
        move(at)
        press(at)
        release(at)
    }

    private companion object {
        const val STEP = 16L

        /** One clock for every mouse of the process, so a later gesture is never earlier than an earlier one. */
        var clock = 1_000_000L
    }
}
