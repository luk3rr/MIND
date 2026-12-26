/*
 * Filename: BoardGestures.kt
 * Created on: December 23, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

private val SCROLL_EDGE = 48.dp
private val SCROLL_STEP = 12.dp

/** How much faster the board scrolls for each pixel the pointer goes into the edge. */
private const val SCROLL_RATE = 0.25f

/**
 * Lets the cards inside be dragged. The mouse and the pen drag as soon as they move; a finger scrolls the board, and
 * drags only after holding still on a card.
 */
@Composable
internal fun Modifier.dragsCards(drag: BoardDrag, enabled: Boolean): Modifier {
    var area: LayoutCoordinates? by remember { mutableStateOf(null) }
    val haptics = LocalHapticFeedback.current
    if (!enabled) return this
    return onGloballyPositioned { area = it }.pointerInput(drag) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            fun window(local: Offset) = area?.localToWindow(local) ?: local
            val task = drag.cardAt(window(down.position))?.takeIf { drag.task == null } ?: return@awaitEachGesture
            val start = if (down.type == PointerType.Touch) {
                if (!heldStill(down)) return@awaitEachGesture
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                down.position
            } else {
                awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }?.position
                    ?: return@awaitEachGesture
            }
            drag.lift(task, window(down.position))
            drag.moveTo(window(start))
            var completed = false
            try {
                completed = carry(down.id) { drag.moveTo(window(it)) }
            } finally {
                drag.release(completed)
            }
        }
    }
}

/**
 * Follows the pointer that holds a card until it is let go. It reads the events before what is inside does, so that a
 * list under the card does not take the movement to scroll itself. `false` when something else took the pointer.
 */
private suspend fun AwaitPointerEventScope.carry(pointer: PointerId, moved: (Offset) -> Unit): Boolean {
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == pointer }
        if (change == null || change.isConsumed) return false
        if (!change.pressed) return true
        if (change.positionChange() != Offset.Zero) {
            moved(change.position)
            change.consume()
        }
    }
}

/** Whether the finger stays down and in place for as long as a long press takes, with nothing else claiming it. */
private suspend fun AwaitPointerEventScope.heldStill(down: PointerInputChange): Boolean =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        do {
            val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id }
            // The click of the card takes the press itself; anything taken after it, as a scroll, ends the wait.
            val still = change != null && change.pressed &&
                (change.changedToDownIgnoreConsumed() || !change.isConsumed) &&
                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
        } while (still)
        false
    } == null

/** Scrolls the board while a card is carried close to either end, along [orientation], of what is in sight. */
@Composable
internal fun AutoScroll(drag: BoardDrag, scroll: ScrollState, orientation: Orientation = Orientation.Vertical) {
    val density = LocalDensity.current
    val edge = with(density) { SCROLL_EDGE.toPx() }
    val most = with(density) { SCROLL_STEP.toPx() }
    fun push(): Float {
        if (drag.task == null || drag.settling) return 0f
        val (start, end, at) = drag.along(orientation)
        val before = start + edge - at
        val after = at - (end - edge)
        return when {
            before > 0 && scroll.canScrollBackward -> -before
            after > 0 && scroll.canScrollForward -> after
            else -> 0f
        }
    }
    val pushing = push() != 0f
    LaunchedEffect(drag, scroll, pushing) {
        while (pushing) {
            withFrameNanos {}
            scroll.scrollBy((push() * SCROLL_RATE).coerceIn(-most, most))
            drag.retarget()
        }
    }
}

/** Where what is in sight starts and ends along [orientation], and where the pointer is. */
private fun BoardDrag.along(orientation: Orientation): Triple<Float, Float, Float> =
    if (orientation == Orientation.Vertical) {
        Triple(viewport.top, viewport.bottom, pointer.y)
    } else {
        Triple(viewport.left, viewport.right, pointer.x)
    }
