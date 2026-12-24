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
import com.luk3rr.mind.ui.reader.InkState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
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
    private val view: ReadingView,
    private val copy: () -> Unit = {},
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
        val action = if (event.isCtrlPressed) ctrlShortcut(event.key, event.isShiftPressed) else plainShortcut(event)
        if (event.key !in MODIFIERS && (event.key != Key.G || event.isShiftPressed)) firstG = null
        action?.invoke()
        return action != null
    }

    private fun ctrlShortcut(key: Key, shift: Boolean): (() -> Unit)? = zoomShortcut(key) ?: when {
        key == Key.F -> ::goToSearch

        // Ctrl+C copies the text selected, unless a field of the reader is being typed in and has its own copy.
        key == Key.C && !model.typing && model.selection.passage != null -> copy

        // Undo and redo of the drawing, unless a field has its own.
        model.typing -> null

        else -> inkHistory(model.ink, key, shift)
    }

    private fun plainShortcut(event: KeyEvent): (() -> Unit)? = pageShortcut(event.key)
        ?: inkShortcut(model, event.key).takeUnless {
            event.isAltPressed || event.isMetaPressed || event.isShiftPressed
        }
        ?: when {
            // Esc lets go of the selection and the area, unless it is leaving a field.
            event.key == Key.Escape && !model.typing && model.selection.hasSomething -> model.selection::clear

            // Then it leaves the reading mode.
            event.key == Key.Escape && !model.typing && view.reading -> view::leave

            else -> vimShortcut(event)
        }

    /** Takes the person to the search for the `/` key, which must not be written into it. */
    private fun focusSearchBySlash(): () -> Unit = {
        // Out of the reading mode the field only appears later, after the character was already dropped.
        model.slashPending = !view.reading
        goToSearch()
    }

    /** Focuses the search; the reading mode has no search field, so it is left first. */
    private fun goToSearch() {
        if (!view.reading) {
            search.requestFocus()
            return
        }
        view.leave()
        scope.launch {
            withFrameNanos {}
            search.requestFocus()
        }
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
            Key.F -> readingModeShortcut(view, model.info != null, shift)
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

/** Undo and redo of the drawing with Ctrl. */
private fun inkHistory(ink: InkState, key: Key, shift: Boolean): (() -> Unit)? = when {
    key == Key.Z && shift -> ink::redo
    key == Key.Z -> ink::undo
    key == Key.Y -> ink::redo
    else -> null
}

/** `A` starts and ends the writing; Delete and Esc act on what is selected, and Esc then leaves the writing. */
private fun inkShortcut(model: ReaderModel, key: Key): (() -> Unit)? {
    val ink = model.ink
    return when {
        model.typing -> null
        (key == Key.Delete || key == Key.Backspace) && ink.selection != null -> ink::deleteSelection
        key == Key.Escape && ink.selection != null -> ink::clearSelection
        key == Key.Escape && ink.writing -> { -> ink.write(false) }
        key == Key.A && model.info != null && ink.allowed -> ink::toggleWriting
        else -> null
    }
}

/** F and Shift+F: the reading mode is entered only over a document that opened, and always left. */
private fun readingModeShortcut(view: ReadingView, opened: Boolean, shift: Boolean): (() -> Unit)? = when {
    !view.reading && !opened -> null
    shift -> view::toggleFocus
    else -> view::toggle
}

/** The scrolling that a held j or k does, one frame at a time. */
private class HeldScroll(private val model: ReaderModel, private val scope: CoroutineScope) {
    /** The j or k that is being held down and the scrolling it started. */
    private var held: Hold? = null

    /** When the last held key was let go, so a release followed at once by a press of the same key is one hold. */
    private var letGo: Pair<Key, TimeSource.Monotonic.ValueTimeMark>? = null

    fun isHolding(key: Key) = held?.key == key

    /** Lets go of the held key: the scrolling stops, after the step a short tap always makes. */
    fun release() {
        held?.let { letGo = it.key to TimeSource.Monotonic.markNow() }
        held?.released = true
        held = null
    }

    /**
     * Scrolls while the key is down, a little on every frame so it is smooth, and at least one step (a short tap is one
     * step). Where the page cannot go any further, a page at a time moves to the next or the previous.
     */
    fun hold(key: Key, direction: Float) {
        // Some systems send a release and a press for every repeat of a held key: that goes on, it is not a new tap.
        val again = letGo?.let { it.first == key && it.second.elapsedNow() < SAME_HOLD }
        release()
        val hold = Hold(key)
        if (again == true) hold.tap = false
        held = hold
        scope.launch { scrollWhileHeld(hold, direction) }
    }

    private suspend fun scrollWhileHeld(hold: Hold, direction: Float) {
        var left = if (hold.tap) KEY_SCROLL_STEP else 0f
        var travelled = 0f
        var last = withFrameNanos { it }
        var going = true
        while (going && (!hold.released || left > 0f)) {
            val now = withFrameNanos { it }
            val seconds = minOf((now - last) / NANOS_PER_SECOND, LONGEST_FRAME)
            last = now
            // The key may have been let go while waiting for the frame: not a step more than what is owed.
            var step = if (hold.released && left <= 0f) 0f else KEY_SCROLL_SPEED * seconds
            if (hold.released) step = minOf(step, left)
            left -= step
            val moved = if (step > 0f) model.spot.scroll?.invoke(direction * step) else 0f
            going = moved != null && !stuck(moved, step, travelled, direction)
            travelled += kotlin.math.abs(moved ?: 0f)
        }
    }

    /** Whether the pages did not move though they were asked to; a press that moved nothing at all turns the page. */
    private fun stuck(moved: Float, step: Float, travelled: Float, direction: Float): Boolean {
        if (moved != 0f || step <= 0f) return false
        if (travelled == 0f && !model.continuous) turnPage(direction)
        return true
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

        /** Whether a short press must make a whole step; not when it goes on from a hold that was just let go. */
        var tap = true
    }
}

private const val NANOS_PER_SECOND = 1_000_000_000f

/** A slow frame must not make a jump: the scrolling counts at most this many seconds for it. */
private const val LONGEST_FRAME = 0.05f

/** A press of the same key this soon after its release goes on with the same hold. */
private val SAME_HOLD = 80.milliseconds
