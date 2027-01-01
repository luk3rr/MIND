/*
 * Filename: ReaderTouch.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a finger on the pages turned out to be. */
private sealed interface Ending {
    data object Hold : Ending

    data object Swipe : Ending

    data object Tap : Ending

    /** Left to the pages, which scroll by themselves. */
    data object Scroll : Ending

    class Zoom(val first: PointerEvent) : Ending
}

/** The round grip at each end of a selection made by touch, and how near a finger must come to take it. */
private val HANDLE = 20.dp
private val HANDLE_REACH = 28.dp

/** A swipe this long turns the page, and it must be this much more across than along. */
private val SWIPE = 64.dp
private const val SWIPE_SLANT = 2f

/** This much of the width at each side turns the page with a tap. */
private const val SIDE = 0.2f

/** Two fingers closer than this, in pixels, give no usable proportion. */
private const val CLOSEST_PINCH = 10f

/** How much of the pinch is on screen before the pages are drawn again at the new zoom, and where it is held. */
internal data class Pinch(val factor: Float, val at: Offset)

/** The middle of the line at one end of a selection, and where its grip is drawn, below it. */
internal class SelectionEnd(val start: Boolean, val line: Offset, val grip: Offset)

/** Where the ends of the text chosen are on screen; empty while there is none or its pages are not shown. */
internal fun selectionEnds(model: ReaderModel, density: Float): List<SelectionEnd> {
    val chosen = model.selection.text?.takeUnless { it.isEmpty } ?: return emptyList()
    return listOf(true to chosen.start, false to chosen.end).mapNotNull { (start, place) ->
        val frame = model.geometry.frameOf(place.page)
        val line = model.layouts[place.page]?.lines?.getOrNull(place.line)
        if (frame == null || line == null) return@mapNotNull null
        val x = frame.left + line.edges[place.offset.coerceIn(0, line.text.length)].toFloat() * frame.scale
        val bottom = frame.top + (line.y + line.height).toFloat() * frame.scale
        val middle = frame.top + (line.y + line.height / 2).toFloat() * frame.scale
        val half = HANDLE.value * density / 2
        SelectionEnd(start, Offset(x, middle), Offset(if (start) x - half else x + half, bottom + half))
    }
}

/**
 * What fingers, and the pen while not writing (see [drawOnThePages]), do over the pages. A finger scrolls (the pages do
 * that themselves); a tap lets the selection go and a second one fits the width; two fingers zoom; holding selects a
 * word, or draws an area where there is no text; the grips move the ends; and across a page that fits the width it
 * turns it.
 */
@Suppress("TooManyFunctions") // one function for each thing a finger or the pen can do
internal class ReaderTouch(
    private val model: ReaderModel,
    private val driver: SelectionDriver,
    private val density: Float,
    /** A tap of a finger or the pen over pages with nothing selected. */
    private val tapped: () -> Unit,
) {
    var pinch: Pinch? by mutableStateOf(null)
        private set

    /** The zoom on screen and whether a swipe turns the page, as the pages last told. */
    var shown = 1f
    var turnsPages = false

    private var lastTap: Pair<Long, Offset>? = null

    /** Whether the last tap was told, so that a second one that fits the width takes it back. */
    private var told = false

    suspend fun AwaitPointerEventScope.finger(down: PointerInputChange) {
        val reach = HANDLE_REACH.value * density
        val end = selectionEnds(model, density).filter { model.touchSelection }
            .minByOrNull { (it.grip - down.position).getDistance() }
            ?.takeIf { (it.grip - down.position).getDistance() <= reach }
        if (end != null) {
            drag(down, end)
        } else {
            watch(down)
        }
    }

    /** Moves one end of the selection: the end stays under the line, not under the finger that covers it. */
    private suspend fun AwaitPointerEventScope.drag(down: PointerInputChange, end: SelectionEnd) {
        down.consume()
        val lift = end.line - down.position
        driver.grab(end.start, end.line.x, end.line.y)
        follow(down.id) { driver.move(it.x + lift.x, it.y + lift.y) }
        driver.release()
    }

    /** Follows one pointer until it is lifted, keeping what it does from the pages. */
    private suspend fun AwaitPointerEventScope.follow(id: PointerId, moved: (Offset) -> Unit) {
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == id } ?: return
            val up = change.changedToUp()
            change.consume()
            if (up) return
            moved(change.position)
        }
    }

    /** A finger that went down on the pages: it becomes a tap, a hold, a pinch, a swipe or a scroll. */
    private suspend fun AwaitPointerEventScope.watch(down: PointerInputChange) {
        var last = down
        var moved = false
        var ending: Ending? = null
        while (ending == null) {
            val event = next(down, last, moved)
            val change = event?.changes?.firstOrNull { it.id == down.id }
            if (change != null) {
                last = change
                moved = moved || (change.position - down.position).getDistance() > viewConfiguration.touchSlop
            }
            ending = endingOf(event, change, down, moved)
        }
        when (ending) {
            Ending.Hold -> hold(down)
            Ending.Swipe -> swipe(down)
            Ending.Tap -> tap(last)
            is Ending.Zoom -> zoom(ending.first)
            Ending.Scroll -> Unit
        }
    }

    /** The next thing the pointers do; `null` when the finger stayed still long enough to be a hold. */
    private suspend fun AwaitPointerEventScope.next(
        down: PointerInputChange,
        last: PointerInputChange,
        moved: Boolean,
    ): PointerEvent? = if (moved) {
        awaitPointerEvent(PointerEventPass.Initial)
    } else {
        val left = viewConfiguration.longPressTimeoutMillis - (last.uptimeMillis - down.uptimeMillis)
        withTimeoutOrNull(left.coerceAtLeast(1)) { awaitPointerEvent(PointerEventPass.Initial) }
    }

    /** What the finger turned out to be doing, or `null` while it is too early to say. */
    private fun endingOf(
        event: PointerEvent?,
        change: PointerInputChange?,
        down: PointerInputChange,
        moved: Boolean,
    ): Ending? = when {
        event == null -> Ending.Hold
        event.changes.count { it.pressed } > 1 -> Ending.Zoom(event)
        change == null -> Ending.Scroll
        moved && turnsPages && across(change.position - down.position) -> Ending.Swipe
        !change.changedToUp() -> null
        moved -> Ending.Scroll
        else -> Ending.Tap
    }

    private fun across(by: Offset) = abs(by.x) > abs(by.y) * SWIPE_SLANT

    private suspend fun AwaitPointerEventScope.hold(down: PointerInputChange) {
        // While writing a finger only scrolls and zooms: a resting one must not select.
        if (model.ink.writing) return
        model.touchSelection = true
        driver.hold(down.position.x, down.position.y)
        follow(down.id) { driver.move(it.x, it.y) }
        driver.release()
    }

    /** -1 or 1 for a tap on the side of a page that turns, which goes back or on; 0 for any other. */
    private fun sideOf(at: Offset): Int {
        val width = model.geometry.areaWidth
        return when {
            !turnsPages || model.ink.writing || model.selection.hasSomething || width <= 0 -> 0
            at.x < width * SIDE -> -1
            at.x > width * (1 - SIDE) -> 1
            else -> 0
        }
    }

    private fun tap(up: PointerInputChange) {
        val side = sideOf(up.position)
        if (side != 0) {
            // Taps on the side follow each other quickly and are never one double tap.
            lastTap = null
            model.goTo(model.page + side)
            return
        }
        val before = lastTap
        val again = before != null && up.uptimeMillis - before.first <= DOUBLE_TAP_MS &&
            (up.position - before.second).getDistance() <= HANDLE_REACH.value * density
        if (again) {
            lastTap = null
            if (told) tapped()
            told = false
            model.fit()
        } else {
            lastTap = up.uptimeMillis to up.position
            told = !model.selection.hasSomething
            if (told) tapped() else model.selection.clear()
        }
    }

    private suspend fun AwaitPointerEventScope.swipe(down: PointerInputChange) {
        var x = down.position.x
        follow(down.id) { x = it.x }
        val by = x - down.position.x
        if (abs(by) >= SWIPE.value * density) model.goTo(model.page + if (by < 0) 1 else -1)
    }

    /** Two fingers: the pages grow on screen as they part, and take the new zoom when one is lifted. */
    private suspend fun AwaitPointerEventScope.zoom(first: PointerEvent) {
        var event = first
        var from = 0f
        while (true) {
            val down = event.changes.filter { it.pressed }
            event.changes.forEach { it.consume() }
            if (down.size < 2) break
            val apart = (down[0].position - down[1].position).getDistance().coerceAtLeast(CLOSEST_PINCH)
            if (from == 0f) from = apart
            val factor = (apart / from).coerceIn(model.zoomBounds.min / shown, model.zoomBounds.max / shown)
            pinch = Pinch(factor, (down[0].position + down[1].position) / 2f)
            event = awaitPointerEvent(PointerEventPass.Initial)
        }
        pinch?.let {
            // A pinch that went nowhere leaves the page fitted to the width as it was.
            if (it.factor != 1f) {
                model.spot.anchor = it.at
                model.zoomTo(shown * it.factor)
            }
        }
        pinch = null
        // The finger that stays down goes on being ignored.
        while (event.changes.any { it.pressed }) {
            event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.forEach { it.consume() }
        }
    }

    suspend fun AwaitPointerEventScope.handle(down: PointerInputChange) {
        // The pen, while not writing, moves around the document as a finger does.
        if (down.type != PointerType.Mouse && down.type != PointerType.Unknown) finger(down)
    }
}

/** Two taps this close in time are one double tap. */
private const val DOUBLE_TAP_MS = 300L

/** The grips of a selection made by touch, drawn over the pages. */
@Composable
internal fun SelectionHandles(model: ReaderModel) {
    if (!model.touchSelection) return
    val density = LocalDensity.current.density
    val half = HANDLE.value * density / 2
    selectionEnds(model, density).forEach { end ->
        Box(
            Modifier.offset { IntOffset((end.grip.x - half).roundToInt(), (end.grip.y - half).roundToInt()) }
                .size(HANDLE)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .testTag(if (end.start) "reader-handle-start" else "reader-handle-end"),
        )
    }
}
