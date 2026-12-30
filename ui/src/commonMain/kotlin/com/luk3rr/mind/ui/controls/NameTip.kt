/*
 * Filename: NameTip.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("MatchingDeclarationName") // the tip names the file; the state of the cut is only its input

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val NAME_TIP_TAG: String = "name-tip"

/** How long the pointer rests before the name is shown. */
internal const val TIP_DELAY_MS = 500L

/** How long a tip opened by a finger stays, unless something else is touched first. */
private const val TOUCH_TIP_MS = 4_000L

private val TIP_WIDTH = 380.dp

/** Whether a name did not fit where it is written; give [read] to the `onTextLayout` of its text. */
class CutText {
    var cut by mutableStateOf(false)
        private set

    fun read(layout: TextLayoutResult) {
        cut = layout.hasVisualOverflow || (layout.lineCount > 0 && layout.isLineEllipsized(layout.lineCount - 1))
    }
}

/** The state of the cut of [name], which starts over with another name. */
@Composable
fun rememberCutText(name: String): CutText = remember(name) { CutText() }

/**
 * Shows all of [name] over [content] while it is cut there: once the pointer rests on it, or on a long touch. Inside a
 * [ContextMenuArea], a long touch is the menu's, which is then headed by the name. The tip never takes the focus.
 */
@Composable
fun NameTip(name: String, cut: CutText, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    NameTip(name, cut.cut, modifier, content)
}

/** A [NameTip] for a name that is left out altogether, or that is [cut] by another rule. */
@Composable
fun NameTip(name: String, cut: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    val menu = LocalContextMenu.current
    if (menu != null) {
        DisposableEffect(menu, name, cut) {
            if (cut) menu.names.add(name)
            onDispose { if (cut) menu.names.remove(name) }
        }
    }
    val gestures = tipGestures(cut, menu, { shown }) { shown = it }
    Box(modifier.then(gestures), propagateMinConstraints = true) {
        content()
        if (shown && cut) Tip(name) { shown = false }
    }
}

/** Asks to [show] the tip when the pointer rests on what has a [cut] name, and to hide it when it leaves or presses. */
@Composable
private fun tipGestures(cut: Boolean, menu: ContextMenuHost?, up: () -> Boolean, show: (Boolean) -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val showing by rememberUpdatedState(show)
    val waiting = remember { arrayOfNulls<Job>(1) }

    fun stop() {
        waiting[0]?.cancel()
        waiting[0] = null
    }

    fun hide() {
        stop()
        showing(false)
    }

    if (!cut) return Modifier
    val mouse = Modifier.pointerInput(Unit) {
        restingPointer(
            arm = {
                // A tip that is already up stays up while the pointer moves over what it names.
                if (!up()) {
                    stop()
                    waiting[0] = scope.launch {
                        delay(TIP_DELAY_MS)
                        showing(true)
                    }
                }
            },
            disarm = ::hide,
        )
    }
    val touch = Modifier.pointerInput(menu) {
        awaitEachGesture {
            val down = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.changedToDown() }
                ?: return@awaitEachGesture
            if (down.type == PointerType.Mouse || menu?.takesLongPress == true) return@awaitEachGesture
            if (!held(down)) return@awaitEachGesture
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            stop()
            showing(true)
            waiting[0] = scope.launch {
                delay(TOUCH_TIP_MS)
                showing(false)
            }
            // The rest of the gesture is the tip's: what is under it must not take it as a click.
            swallow()
        }
    }
    return mouse.then(touch)
}

/**
 * Follows the mouse: [arm] is called each time it moves while it may still be waiting, so that the wait counts from
 * when it rests, and [disarm] when it leaves, presses or scrolls. After a click nothing is armed until it comes again.
 */
private suspend fun PointerInputScope.restingPointer(arm: () -> Unit, disarm: () -> Unit) {
    awaitPointerEventScope {
        var pressed = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.none { it.type == PointerType.Mouse }) continue
            when (event.type) {
                PointerEventType.Enter -> {
                    pressed = false
                    arm()
                }

                PointerEventType.Move -> if (!pressed) arm()

                PointerEventType.Press, PointerEventType.Scroll, PointerEventType.Exit -> {
                    pressed = event.type != PointerEventType.Exit
                    disarm()
                }
            }
        }
    }
}

/** The box of the name, under what it belongs to, or over it where there is no room, always inside the window. */
@Composable
private fun Tip(name: String, dismiss: () -> Unit) {
    val area = rememberVisibleArea()
    val visible = area.value
    val position = remember(visible) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset = CursorRoom(anchorBounds, visible ?: IntRect(IntOffset.Zero, windowSize))
                .place(popupContentSize)
        }
    }
    val palette = LocalPalette.current
    Popup(position, onDismissRequest = dismiss, properties = PopupProperties(focusable = false)) {
        Surface(
            Modifier.padding(Space.xs).widthIn(max = TIP_WIDTH).testTag(NAME_TIP_TAG),
            shape = CONTROL_SHAPE,
            color = palette.frame,
            contentColor = palette.text,
            border = BorderStroke(1.dp, palette.line),
            shadowElevation = 4.dp,
        ) {
            Text(
                name,
                Modifier.padding(horizontal = Space.s, vertical = Space.xs),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
