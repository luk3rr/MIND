/*
 * Filename: SelectionDriver.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.withFrameNanos
import com.luk3rr.mind.core.contract.PageLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** How fast the pages scroll, in dp per second, when the pointer is at the very edge of the area while selecting. */
private const val EDGE_SCROLL_SPEED = 900f

/** A slow frame must not make a jump: the scrolling counts at most this many seconds for it. */
private const val LONGEST_FRAME = 0.05f
private const val NANOS_PER_SECOND = 1_000_000_000f

/** How long the page stays as it is after the selection took it to the next one, so one push turns one page. */
private val TURN_PAUSE = 500.milliseconds

/** The clicks of one place count together when they come this close, in pixels. */
private const val SAME_PLACE = 8f

/** A multiple click is at most a triple one. */
private const val MOST_CLICKS = 3

/**
 * Turns what the pointer does over the pages into a selection: a drag selects text from where it went down, a double
 * or triple click a word or a line, a click with shift extends the selection, and a drag with Alt draws the area to
 * cut. The lines of a page are read when the pointer first touches it, so a step may wait for them.
 */
@Suppress("TooManyFunctions") // one function for each thing a pointer can start or do to a selection
internal class SelectionDriver(
    private val model: ReaderModel,
    private val scope: CoroutineScope,
    /** The size of a dp in pixels. */
    private val density: Float,
    /** How long two clicks may be apart to count as one multiple click, in milliseconds. */
    private val doubleClick: Long,
) {
    private val geometry get() = model.geometry
    private val selection get() = model.selection

    private sealed interface Gesture

    private class Texting(val press: PageSpot, val shift: Boolean, val clicks: Int) : Gesture {
        /** The part chosen when the pointer went down (a word, a line or nothing); a drag goes on from it. */
        var base: TextSelection? = null
        var anchor: TextPos? = null

        /** The pointer was let go, maybe before the lines of the page it went down on were read. */
        var released = false
    }

    private class Drawing(val page: Int, val from: PageSpot) : Gesture

    private var gesture: Gesture? = null

    /** The last gesture begun, also after it ended: a step that waited for a page is stale only if another began. */
    private var latest: Gesture? = null
    private var pointerX = 0f
    private var pointerY = 0f
    private var edge: Job? = null
    private val counter = ClickCounter(doubleClick)
    private var turnedAt: TimeSource.Monotonic.ValueTimeMark? = null

    /** The selection that begins now is of the mouse: it has no grips. */
    fun byMouse() {
        model.touchSelection = false
    }

    /** The pointer went down at ([x], [y]) of the area at [time] (milliseconds). */
    fun press(x: Float, y: Float, time: Long, alt: Boolean, shift: Boolean) {
        val spot = geometry.locate(x, y) ?: return
        pointerX = x
        pointerY = y
        selection.withoutText = null
        if (alt && !model.flowing) {
            selection.select(null)
            gesture = Drawing(spot.page, spot)
            latest = gesture
        } else {
            val texting = Texting(spot, shift, counter.next(x, y, time))
            gesture = texting
            latest = texting
            scope.launch { begin(texting) }
        }
        startEdgeScroll()
    }

    /** A finger held at ([x], [y]): the word there is selected, or an area is drawn where there is no text. */
    fun hold(x: Float, y: Float) {
        val spot = geometry.locate(x, y) ?: return
        pointerX = x
        pointerY = y
        selection.withoutText = null
        val held = Texting(spot, shift = false, clicks = 2)
        gesture = held
        latest = held
        scope.launch {
            val layout = model.layoutOf(spot.page)
            if (latest !== held || layout == null) return@launch
            if (isOverText(layout, spot.x, spot.y)) {
                begin(held)
            } else if (gesture === held && !model.flowing) {
                selection.select(null)
                selection.withoutText = spot.page.takeIf { layout.lines.isEmpty() }
                gesture = Drawing(spot.page, spot)
                latest = gesture
            }
        }
        startEdgeScroll()
    }

    /** Takes the start or the end of the selection to move it: the other end stays where it is. */
    fun grab(start: Boolean, x: Float, y: Float) {
        val chosen = selection.text ?: return
        val fixed = if (start) chosen.end else chosen.start
        val moving = if (start) chosen.start else chosen.end
        val held = Texting(PageSpot(moving.page, 0.0, 0.0), shift = false, clicks = 1)
        held.base = TextSelection(fixed, fixed)
        held.anchor = fixed
        gesture = held
        latest = held
        pointerX = x
        pointerY = y
        startEdgeScroll()
    }

    /** The page to say has no text to select; a flowing book has only text, and nothing to cut instead. */
    private fun withoutText(page: Int, layout: PageLayout?): Int? = page.takeIf { layout != null && !model.flowing }

    private suspend fun begin(texting: Texting) {
        val layout = model.layoutOf(texting.press.page)
        if (latest !== texting) return
        val place = layout?.let { placeAt(it, texting.press.page, texting.press.x, texting.press.y) }
        if (layout == null || place == null) {
            selection.select(null)
            selection.withoutText = withoutText(texting.press.page, layout)
            return
        }
        val previous = selection.text?.takeUnless { it.isEmpty }
        val extending = texting.shift && previous != null && texting.clicks == 1
        val base = when {
            texting.clicks >= MOST_CLICKS -> lineAt(layout, place)
            texting.clicks == 2 -> wordAt(layout, place)
            extending -> TextSelection(checkNotNull(previous).anchor, previous.anchor)
            else -> TextSelection(place, place)
        }
        texting.base = base
        texting.anchor = base.start
        selection.select(if (extending) checkNotNull(previous).extendedTo(place) else base)
        extend(texting)
        if (texting.released || texting.clicks >= 2) settle()
    }

    /** The pointer moved to ([x], [y]) with the button down. */
    fun move(x: Float, y: Float) {
        pointerX = x
        pointerY = y
        follow()
    }

    /** Moves the end of the selection, or the corner of the area, to where the pointer is. */
    private fun follow() {
        when (val current = gesture) {
            is Texting -> scope.launch { extend(current) }
            is Drawing -> draw(current)
            null -> Unit
        }
    }

    private suspend fun extend(texting: Texting) {
        val base = texting.base ?: return
        val spot = geometry.locate(pointerX, pointerY) ?: return
        val layout = model.layoutOf(spot.page)
        if (latest !== texting || layout == null) return
        val place = placeAt(layout, spot.page, spot.x, spot.y) ?: return
        val chosen = when {
            texting.shift && texting.clicks == 1 -> TextSelection(base.start, place)
            place >= base.end -> TextSelection(base.start, place)
            place < base.start -> TextSelection(base.end, place)
            else -> base
        }
        // A move that waited and changes nothing must not throw away the passage already read.
        if (chosen != selection.text) selection.select(chosen)
    }

    private fun draw(drawing: Drawing) {
        val info = model.info ?: return
        val size = info.pages.getOrNull(drawing.page - 1) ?: return
        val to = geometry.pointOn(drawing.page, pointerX, pointerY) ?: return
        val area = areaBetween(
            drawing.from.x / size.width,
            drawing.from.y / size.height,
            to.x / size.width,
            to.y / size.height,
        )
        if (area != null) selection.withoutText = null
        selection.drawing = area?.let { PickedArea(drawing.page, it) }
    }

    /** The pointer was let go: the selection is final and its text is read, or the area is kept. */
    fun release() {
        val finished = gesture
        gesture = null
        edge?.cancel()
        edge = null
        when (finished) {
            is Texting -> {
                finished.released = true
                if (finished.base != null) scope.launch { settle() }
            }

            is Drawing -> {
                val area = selection.drawing
                selection.drawing = null
                if (area != null) selection.chooseArea(area.page, area.area)
            }

            null -> Unit
        }
    }

    private suspend fun settle() {
        val chosen = selection.text
        if (chosen == null || chosen.isEmpty) {
            selection.select(null)
        } else {
            selection.settle(model::layoutOf)
        }
    }

    /** While the button is down, the pages scroll when the pointer is in the strip at the top or bottom of the area. */
    private fun startEdgeScroll() {
        edge?.cancel()
        edge = scope.launch {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val seconds = minOf((now - last) / NANOS_PER_SECOND, LONGEST_FRAME)
                last = now
                val margin = EDGE_STRIP * density
                val over = geometry.overshoot(pointerY, margin)
                if (over != 0f) scrollBy(over / margin * EDGE_SCROLL_SPEED * seconds)
            }
        }
    }

    private fun scrollBy(dp: Float) {
        val scroll = model.spot.scroll ?: return
        scope.launch {
            val moved = scroll(dp)
            if (moved == 0f && !model.continuous) turnPage(dp)
            follow()
        }
    }

    /** In the way of reading that shows one page, the edge that cannot scroll more brings the next or the last page. */
    private fun turnPage(direction: Float) {
        if (turnedAt?.let { it.elapsedNow() < TURN_PAUSE } == true) return
        turnedAt = TimeSource.Monotonic.markNow()
        if (direction > 0) {
            model.goTo(model.page + 1)
        } else if (model.page > 1) {
            model.goTo(model.page - 1, toEnd = true)
        }
    }
}

/** Whether a point of a page, in points, is on one of its lines, with a little room around it. */
private fun isOverText(layout: PageLayout, x: Double, y: Double) = layout.lines.any {
    y in it.y - TEXT_REACH..it.y + it.height + TEXT_REACH &&
        x in it.edges.first() - TEXT_REACH..it.edges.last() + TEXT_REACH
}

/** How far from a line, in points, a held finger still means its text. */
private const val TEXT_REACH = 4.0

/** Counts the clicks that come one after another at the same place. */
private class ClickCounter(private val within: Long) {
    private var last: Triple<Long, Pair<Float, Float>, Int>? = null

    fun next(x: Float, y: Float, time: Long): Int {
        val before = last
        val again = before != null && time - before.first <= within &&
            abs(before.second.first - x) <= SAME_PLACE && abs(before.second.second - y) <= SAME_PLACE
        val count = if (again) minOf(checkNotNull(before).third + 1, MOST_CLICKS) else 1
        last = Triple(time, x to y, count)
        return count
    }
}

/** The height of the strip at the top and bottom of the area that scrolls it while selecting, in dp. */
private const val EDGE_STRIP = 48f
