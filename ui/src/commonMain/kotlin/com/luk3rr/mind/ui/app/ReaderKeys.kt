/*
 * Filename: ReaderKeys.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** How far a short tap of j or k scrolls, in dp: a fixed step, so the page moves the same way every time. */
internal const val KEY_SCROLL_STEP = 120f

/** How fast j and k scroll while the key stays down, in dp per second: steady, a little on every frame. */
internal const val KEY_SCROLL_SPEED = 900f

/** The second g of `gg` has to come within this time of the first. */
private val DOUBLE_G = 1.seconds

private val MODIFIERS = setOf(
    Key.ShiftLeft,
    Key.ShiftRight,
    Key.CtrlLeft,
    Key.CtrlRight,
    Key.AltLeft,
    Key.AltRight,
    Key.MetaLeft,
    Key.MetaRight,
)

/**
 * The keys of the reader: the arrows, PageUp and PageDown, Ctrl with + - 0 F, and the keys of vim (j k h l, gg G, /, n
 * N) while no text is being typed in the reader.
 */
internal class ReaderKeys(
    private val model: ReaderModel,
    private val search: FocusRequester,
    private val scope: CoroutineScope,
    private val zoom: () -> Float,
) {
    private var firstG: TimeSource.Monotonic.ValueTimeMark? = null

    private val scrolling = HeldScroll(model, scope)

    /** Carries out the key if the reader has a use for it; tells whether it did. */
    fun handle(event: KeyEvent): Boolean {
        if (event.type == KeyEventType.KeyUp) {
            if (scrolling.isHolding(event.key)) release()
            return false
        }
        if (event.type != KeyEventType.KeyDown) return false
        // The repeats of a held j or k only keep it going: the scrolling of the first press goes on by itself.
        if (scrolling.isHolding(event.key) && !event.isCtrlPressed) return true
        val action: (() -> Unit)? = when {
            event.isCtrlPressed -> zoomShortcut(event.key) ?: focusSearch().takeIf { event.key == Key.F }
            else -> pageShortcut(event.key) ?: vimShortcut(event)
        }
        if (event.key !in MODIFIERS && (event.key != Key.G || event.isShiftPressed)) firstG = null
        action?.invoke()
        return action != null
    }

    private fun focusSearch(): () -> Unit = { search.requestFocus() }

    /** Takes the person to the search for the `/` key, which must not be written into it. */
    private fun focusSearchBySlash(): () -> Unit = {
        model.slashPending = true
        search.requestFocus()
    }

    private fun zoomShortcut(key: Key): (() -> Unit)? = when (key) {
        Key.Equals, Key.Plus, Key.NumPadAdd -> { -> model.zoomBy(ZOOM_STEP, zoom()) }
        Key.Minus, Key.NumPadSubtract -> { -> model.zoomBy(-ZOOM_STEP, zoom()) }
        Key.Zero, Key.NumPad0 -> model::fit
        else -> null
    }

    /** The arrows turn the page; in the continuous mode the page keys scroll the usual way. */
    private fun pageShortcut(key: Key): (() -> Unit)? = when {
        key == Key.DirectionRight || (key == Key.PageDown && !model.continuous) -> { -> model.goTo(model.page + 1) }
        key == Key.DirectionLeft || (key == Key.PageUp && !model.continuous) -> { -> model.goTo(model.page - 1) }
        else -> null
    }

    private fun vimShortcut(event: KeyEvent): (() -> Unit)? {
        if (model.typing || event.isAltPressed || event.isMetaPressed) return null
        if (event.key == Key.Slash || event.utf16CodePoint == '/'.code) return focusSearchBySlash()
        val shift = event.isShiftPressed
        return when (event.key) {
            Key.G -> if (shift) { -> model.goTo(model.total, toEnd = true) } else ::startOrFinishG
            Key.N -> { -> model.moveHit(if (shift) -1 else 1) }
            else -> if (shift) null else plainLetter(event.key)
        }
    }

    private fun plainLetter(key: Key): (() -> Unit)? = when (key) {
        Key.J -> { -> scrolling.hold(Key.J, 1f) }
        Key.K -> { -> scrolling.hold(Key.K, -1f) }
        Key.L -> { -> model.goTo(model.page + 1) }
        Key.H -> { -> model.goTo(model.page - 1) }
        else -> null
    }

    private fun startOrFinishG() {
        val first = firstG
        if (first != null && first.elapsedNow() < DOUBLE_G) {
            firstG = null
            model.goTo(1)
        } else {
            firstG = TimeSource.Monotonic.markNow()
        }
    }

    /** Lets go of the held key (also when the reader loses the focus): the scrolling stops. */
    fun release() = scrolling.release()
}

/** The scrolling that a held j or k does, one frame at a time. */
private class HeldScroll(private val model: ReaderModel, private val scope: CoroutineScope) {
    /** The j or k that is being held down and the scrolling it started. */
    private var held: Hold? = null

    fun isHolding(key: Key) = held?.key == key

    /** Lets go of the held key: the scrolling stops, after the step a short tap always makes. */
    fun release() {
        held?.released = true
        held = null
    }

    /**
     * Scrolls while the key is down, a little on every frame so it is smooth, and at least one step (a short tap is one
     * step). Where the page cannot go any further, a page at a time moves to the next or the previous.
     */
    fun hold(key: Key, direction: Float) {
        release()
        val hold = Hold(key)
        held = hold
        scope.launch { scrollWhileHeld(hold, direction) }
    }

    private suspend fun scrollWhileHeld(hold: Hold, direction: Float) {
        var left = KEY_SCROLL_STEP
        var travelled = 0f
        var last = withFrameNanos { it }
        while (!hold.released || left > 0f) {
            val now = withFrameNanos { it }
            var step = KEY_SCROLL_SPEED * (now - last) / NANOS_PER_SECOND
            last = now
            if (hold.released) step = minOf(step, left)
            left -= step
            val moved = model.spot.scroll?.invoke(direction * step) ?: return
            if (moved == 0f && step > 0f) {
                // Only a press that could not move the page at all turns to the next one.
                if (travelled == 0f && !model.continuous) turnPage(direction)
                return
            }
            travelled += kotlin.math.abs(moved)
        }
    }

    private fun turnPage(direction: Float) {
        if (direction > 0) {
            model.goTo(model.page + 1)
        } else if (model.page > 1) {
            model.goTo(model.page - 1, toEnd = true)
        }
    }

    private class Hold(val key: Key) {
        var released = false
    }
}

private const val NANOS_PER_SECOND = 1_000_000_000f
