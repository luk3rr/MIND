/*
 * Filename: PageGeometry.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

/** Where a page is in the area of the reader, in pixels, and how many pixels a point of the page takes. */
internal class PageFrame(val left: Float, val top: Float, val width: Float, val height: Float, val scale: Float)

/** A point on a page, in points of the page (it may lie outside it, when the pointer is beside the page). */
internal class PageSpot(val page: Int, val x: Double, val y: Double)

/** The pages that are on screen and where, so a pointer position in the area can be told as a page and a point. */
internal class PageGeometry {
    private val frames = mutableMapOf<Int, PageFrame>()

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
        val frame = near.value
        return PageSpot(
            near.key,
            ((x - frame.left) / frame.scale).toDouble(),
            ((y - frame.top) / frame.scale).toDouble(),
        )
    }

    private fun distanceAcross(frame: PageFrame, y: Float) = when {
        y < frame.top -> frame.top - y
        y > frame.top + frame.height -> y - (frame.top + frame.height)
        else -> 0f
    }

    /** The page whose frame holds the position, with no tolerance. */
    fun pageAt(x: Float, y: Float): Int? = frames.entries.firstOrNull { (_, f) ->
        x >= f.left && x <= f.left + f.width && y >= f.top && y <= f.top + f.height
    }?.key

    /** How far past the edge of the pages (negative above) is a position, for scrolling; zero inside. */
    fun overshoot(y: Float, height: Float, margin: Float): Float = when {
        y < margin -> -(margin - y).coerceAtMost(margin)
        y > height - margin -> (y - (height - margin)).coerceAtMost(margin)
        else -> 0f
    }
}
