/*
 * Filename: PanelWidth.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.app.SessionMemory

internal val DEFAULT_PANEL_WIDTH = 230.dp
private val NARROWEST_PANEL = 200.dp
private val WIDEST_PANEL = 600.dp

/** The most of the screen a panel beside the content takes. */
private const val SHARE_BESIDE = 0.5f

/**
 * How wide the person likes a side panel, a choice of this device kept under [key] in [memory]. What is kept is what
 * was chosen: a narrow window shows less without losing it.
 */
class PanelWidth(private val memory: SessionMemory? = null, private val key: String = "") {
    private var chosen by mutableStateOf(memory?.preference(key)?.toFloatOrNull()?.takeIf { it > 0f }?.dp)

    /** The width to show where the screen has at most [most] for the panel. */
    internal fun shown(most: Dp): Dp = within(chosen ?: DEFAULT_PANEL_WIDTH, most)

    /** Takes [width] while the edge is dragged; [keep] writes it down when it is let go. */
    internal fun drag(width: Dp, most: Dp) {
        chosen = within(width, most)
    }

    internal fun keep() {
        memory?.savePreference(key, chosen?.value?.toString())
    }

    internal fun reset() {
        chosen = null
        keep()
    }

    private fun within(width: Dp, most: Dp): Dp {
        val widest = minOf(WIDEST_PANEL, most).coerceAtLeast(0.dp)
        return width.coerceIn(minOf(NARROWEST_PANEL, widest), widest)
    }

    companion object {
        /** The widest a panel can be beside the content of a screen [room] wide. */
        internal fun beside(room: Dp): Dp = room * SHARE_BESIDE
    }
}
