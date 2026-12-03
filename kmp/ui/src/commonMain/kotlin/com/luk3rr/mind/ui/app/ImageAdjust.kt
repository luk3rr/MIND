/*
 * Filename: ImageAdjust.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntRect
import kotlin.math.roundToInt

/** The most that can be cut from one edge. */
internal const val MAX_CUT = 90

private const val LEAST_KEPT = 10
private const val PERCENT = 100.0
private const val QUARTER = 90
private const val HALF = 180
private const val THREE_QUARTERS = 270
private const val FULL = 360

internal enum class Edge(val label: String) {
    LEFT("Cortar à esquerda"),
    TOP("Cortar em cima"),
    RIGHT("Cortar à direita"),
    BOTTOM("Cortar embaixo"),
}

/** What the person did to a picture: turns of 90 degrees clockwise and the edges cut off, as percentages. */
internal data class Adjust(
    val rotation: Int = 0,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
) {
    val sideways: Boolean get() = rotation == QUARTER || rotation == THREE_QUARTERS

    fun of(edge: Edge) = when (edge) {
        Edge.LEFT -> left
        Edge.TOP -> top
        Edge.RIGHT -> right
        Edge.BOTTOM -> bottom
    }

    /** Turns by 90 degrees; the cuts follow the edges they were on, so they reset. */
    fun turned(clockwise: Boolean) = Adjust((rotation + if (clockwise) QUARTER else THREE_QUARTERS) % FULL)

    /** Moves one edge, keeping at least one tenth of the picture between opposite edges. */
    fun cut(edge: Edge, percent: Int): Adjust {
        val opposite = of(Edge.entries[(edge.ordinal + 2) % Edge.entries.size])
        val value = percent.coerceIn(0, minOf(MAX_CUT, PERCENT.toInt() - LEAST_KEPT - opposite))
        return when (edge) {
            Edge.LEFT -> copy(left = value)
            Edge.TOP -> copy(top = value)
            Edge.RIGHT -> copy(right = value)
            Edge.BOTTOM -> copy(bottom = value)
        }
    }
}

private fun part(side: Int, percent: Int) = (side * percent / PERCENT).roundToInt()

/** The part of the turned picture that is kept, in whole pixels (never empty). */
internal fun keptBox(width: Int, height: Int, adjust: Adjust): IntRect {
    val across = if (adjust.sideways) height else width
    val down = if (adjust.sideways) width else height
    val x = minOf(across - 1, part(across, adjust.left))
    val y = minOf(down - 1, part(down, adjust.top))
    val kept = maxOf(1, across - x - part(across, adjust.right))
    val tall = maxOf(1, down - y - part(down, adjust.bottom))
    return IntRect(x, y, x + kept, y + tall)
}

/** [picture] turned and cut as [adjust] says. */
internal fun adjusted(picture: ImageBitmap, adjust: Adjust): ImageBitmap {
    val across = if (adjust.sideways) picture.height else picture.width
    val down = if (adjust.sideways) picture.width else picture.height
    val box = keptBox(picture.width, picture.height, adjust)
    val result = ImageBitmap(box.width, box.height)
    val canvas = Canvas(result)
    canvas.translate(-box.left.toFloat(), -box.top.toFloat())
    when (adjust.rotation) {
        QUARTER -> canvas.translate(across.toFloat(), 0f)
        HALF -> canvas.translate(across.toFloat(), down.toFloat())
        THREE_QUARTERS -> canvas.translate(0f, down.toFloat())
    }
    canvas.rotate(adjust.rotation.toFloat())
    canvas.drawImage(picture, Offset.Zero, Paint())
    return result
}
