/*
 * Filename: PageGeometry.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset

/** Where a page is in the area of the reader, in pixels, and how many pixels a point of the page takes. */
internal class PageFrame(val left: Float, val top: Float, val width: Float, val height: Float, val scale: Float)

/** A point on a page, in points of the page (it may lie outside it, when the pointer is beside the page). */
internal class PageSpot(val page: Int, val x: Double, val y: Double)

/** The pages that are on screen and where, so a pointer position in the area can be told as a page and a point. */
internal class PageGeometry {
    private val frames = mutableStateMapOf<Int, PageFrame>()

    /** Where the area of the reader is in its window, to tell where the pages are inside it. */
    var origin: Offset = Offset.Zero

    /** The size of the area of the reader, in pixels. */
    var areaWidth by mutableStateOf(0f)
    var areaHeight by mutableStateOf(0f)

    fun place(page: Int, frame: PageFrame) {
        frames[page] = frame
    }

    fun remove(page: Int) {
        frames.remove(page)
    }

    fun frameOf(page: Int): PageFrame? = frames[page]

    /** The page under a position of the area, or else the nearest above or below it; `null` with none on screen. */
    fun locate(x: Float, y: Float): PageSpot? {
        val near = frames.entries.minByOrNull { (_, frame) -> distanceAcross(frame, y) } ?: return null
        return spotOn(near.key, near.value, x, y)
    }

    /** The point of a given page a position of the area is over, or beside; `null` when the page is not on screen. */
    fun pointOn(page: Int, x: Float, y: Float): PageSpot? = frames[page]?.let { spotOn(page, it, x, y) }

    private fun spotOn(page: Int, frame: PageFrame, x: Float, y: Float) =
        PageSpot(page, ((x - frame.left) / frame.scale).toDouble(), ((y - frame.top) / frame.scale).toDouble())

    private fun distanceAcross(frame: PageFrame, y: Float) = when {
        y < frame.top -> frame.top - y
        y > frame.top + frame.height -> y - (frame.top + frame.height)
        else -> 0f
    }

    /**
     * How far into the edge strip (of [margin] pixels, top and bottom) of the area a position is, to scroll: negative
     * near the top, positive near the bottom and zero elsewhere.
     */
    fun overshoot(y: Float, margin: Float): Float = when {
        y < margin -> -(margin - y).coerceAtMost(margin)
        y > areaHeight - margin -> (y - (areaHeight - margin)).coerceAtMost(margin)
        else -> 0f
    }
}
