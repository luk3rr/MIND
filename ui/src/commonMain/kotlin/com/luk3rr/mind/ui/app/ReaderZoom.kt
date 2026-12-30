/*
 * Filename: ReaderZoom.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.reader.safeScale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The zoom of an ordinary page, where the buttons move by quarters. A zoom is dp for each point of the page. */
internal const val MIN_ZOOM = 0.5f
internal const val MAX_ZOOM = 3f
internal const val ZOOM_STEP = 0.25f

/** How much each step grows or shrinks outside the ordinary range, where a quarter is too much or too little. */
private const val ZOOM_RATIO = 1.25f

/** Room left beside and below a page fitted to the area, in dp. */
internal const val PAGE_SIDE_ROOM = 32f
private const val PAGE_END_ROOM = 16f

/** How far below the whole page, and above the width of the area, the zoom goes. */
private const val BELOW_FIT_PAGE = 0.5f
private const val ABOVE_FIT_WIDTH = 4f

/** The longest side of a page on screen, in pixels: the layout cannot measure much more than this. */
private const val LONGEST_SIDE = 30_000f

/** The largest zoom [page] can be laid out at; a larger one leaves it at this size. */
internal fun measurableZoom(page: PageSize, density: Float): Float =
    LONGEST_SIDE / (max(max(page.width, page.height).toFloat(), 1f) * density)

/** Pages are drawn at twentieths of a pixel per point, so small changes of width reuse a drawing. */
private const val SCALE_STEPS = 20.0

/**
 * The scale [page] is drawn at to be shown at [zoom]. Sharp up to the largest picture that is drawn; past it the same
 * picture is stretched instead of drawn again.
 */
internal fun drawScale(page: PageSize, zoom: Float, density: Float): Double = safeScale(
    (zoom * density * SCALE_STEPS).roundToInt() / SCALE_STEPS,
    page.width * page.height,
)

/** The zooms a document can be seen at. */
internal data class ZoomBounds(val min: Float = MIN_ZOOM, val max: Float = MAX_ZOOM)

/** The zoom at which [page] is as wide as an area [width] dp wide. */
internal fun fitWidthZoom(page: PageSize, width: Float): Float =
    max(width - PAGE_SIDE_ROOM, 1f) / max(page.width.toFloat(), 1f)

/** The zoom at which the whole of [page] is seen in the area. */
private fun fitPageZoom(page: PageSize, width: Float, height: Float): Float =
    min(fitWidthZoom(page, width), max(height - PAGE_END_ROOM, 1f) / max(page.height.toFloat(), 1f))

/**
 * The zooms of a document in an area of [width] by [height] dp: whatever the sizes of its pages, every one can be seen
 * whole and read closely. A page of another size only widens them.
 */
internal fun zoomBounds(pages: List<PageSize>, width: Float, height: Float, density: Float): ZoomBounds {
    if (pages.isEmpty()) return ZoomBounds()
    val whole = pages.minOf { fitPageZoom(it, width, height) }
    val close = pages.maxOf { fitWidthZoom(it, width) } * ABOVE_FIT_WIDTH
    // The smallest page sets it: a larger one in the same document stops growing by itself (see measurableZoom).
    val measurable = pages.maxOf { measurableZoom(it, density) }
    return ZoomBounds(min(MIN_ZOOM, whole * BELOW_FIT_PAGE), min(max(MAX_ZOOM, close), measurable))
}

/** The zoom a press of "+" or "−" goes to from [shown], the zoom on screen. */
internal fun zoomStep(shown: Float, closer: Boolean): Float = if (closer) {
    when {
        shown < MIN_ZOOM -> min(shown * ZOOM_RATIO, MIN_ZOOM)
        shown < MAX_ZOOM -> quarter(shown + ZOOM_STEP)
        else -> shown * ZOOM_RATIO
    }
} else {
    when {
        shown > MAX_ZOOM -> max(shown / ZOOM_RATIO, MAX_ZOOM)
        shown > MIN_ZOOM -> max(quarter(shown - ZOOM_STEP), MIN_ZOOM)
        else -> shown / ZOOM_RATIO
    }
}

private fun quarter(zoom: Float) = (zoom / ZOOM_STEP).roundToInt() * ZOOM_STEP
