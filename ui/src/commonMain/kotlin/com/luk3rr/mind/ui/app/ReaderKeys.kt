/*
 * Filename: ReaderKeys.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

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

/** How far j and k scroll, in dp: a fixed step, so the page moves the same way every time. */
internal const val KEY_SCROLL_STEP = 120f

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

    /** Carries out the key if the reader has a use for it; tells whether it did. */
    fun handle(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val action: (() -> Unit)? = when {
            event.isCtrlPressed -> zoomShortcut(event.key) ?: focusSearch().takeIf { event.key == Key.F }
            else -> pageShortcut(event.key) ?: vimShortcut(event)
        }
        if (event.key !in MODIFIERS && (event.key != Key.G || event.isShiftPressed)) firstG = null
        action?.invoke()
        return action != null
    }

    private fun focusSearch(): () -> Unit = { search.requestFocus() }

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
        if (event.key == Key.Slash || event.utf16CodePoint == '/'.code) return focusSearch()
        val shift = event.isShiftPressed
        return when (event.key) {
            Key.G -> if (shift) { -> model.goTo(model.total, toEnd = true) } else ::startOrFinishG
            Key.N -> { -> model.moveHit(if (shift) -1 else 1) }
            else -> if (shift) null else plainLetter(event.key)
        }
    }

    private fun plainLetter(key: Key): (() -> Unit)? = when (key) {
        Key.J -> { -> scrollBy(KEY_SCROLL_STEP) }
        Key.K -> { -> scrollBy(-KEY_SCROLL_STEP) }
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

    /** Scrolls inside the page; where it cannot go any further, a page at a time moves to the next or the previous. */
    private fun scrollBy(dp: Float) {
        scope.launch {
            val moved = model.spot.scroll?.invoke(dp) ?: return@launch
            if (moved != 0f || model.continuous) return@launch
            if (dp > 0) {
                model.goTo(model.page + 1)
            } else if (model.page > 1) {
                model.goTo(model.page - 1, toEnd = true)
            }
        }
    }
}
