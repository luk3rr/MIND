/*
 * Filename: CursorPopup.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/**
 * The part of the window that is really free, above the on-screen keyboard and clear of the bars of the system, in
 * window coordinates; `null` where all of the window is.
 */
@Composable
internal expect fun rememberVisibleArea(): State<IntRect?>

/** The room over and under the line of the cursor inside [area]; a cursor outside of it counts as on its edge. */
internal class CursorRoom(cursor: IntRect, private val area: IntRect) {
    private val top = cursor.top.coerceIn(area.top, area.bottom)
    private val bottom = cursor.bottom.coerceIn(area.top, area.bottom)
    private val left = cursor.left
    private val above = top - area.top
    private val below = area.bottom - bottom

    /** The tallest a popup may be to fit on one side of the cursor. */
    val height: Int get() = maxOf(above, below)

    /** Under the cursor when it fits there, or else on the side with more room, never leaving the area. */
    fun place(popup: IntSize): IntOffset {
        val under = popup.height <= below || below >= above
        val y = if (under) bottom else top - popup.height
        return IntOffset(
            left.coerceAtMost(area.right - popup.width).coerceAtLeast(area.left),
            y.coerceAtMost(area.bottom - popup.height).coerceAtLeast(area.top),
        )
    }
}

/**
 * A list that follows the cursor of a field without taking its focus. [cursor] is in the coordinates of the box this
 * is composed in; [content] is no taller than the height it is given and scrolls past it.
 */
@Composable
internal fun CursorPopup(cursor: Rect, content: @Composable (maxHeight: Dp) -> Unit) {
    val area = rememberVisibleArea()
    val room = remember { mutableIntStateOf(Int.MAX_VALUE) }
    val visible = area.value
    // A new one whenever the cursor or the free area changes, which is what places the popup again.
    val position = remember(cursor, visible) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val placed = CursorRoom(
                    cursor.roundToIntRect().translate(anchorBounds.topLeft),
                    visible ?: IntRect(IntOffset.Zero, windowSize),
                )
                room.intValue = placed.height
                return placed.place(popupContentSize)
            }
        }
    }
    val density = LocalDensity.current
    Popup(position, properties = PopupProperties(focusable = false)) {
        content(if (room.intValue == Int.MAX_VALUE) Dp.Infinity else with(density) { room.intValue.toDp() })
    }
}
