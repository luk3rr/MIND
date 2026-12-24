/*
 * Filename: InkIcon.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

// The numbers are the coordinates of the drawings.
@file:Suppress("MagicNumber")

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

/** The drawings on the buttons of the ink bar, on a square of 24 units: letters for them are missing in many fonts. */
internal enum class InkIcon { PEN, HIGHLIGHTER, RECTANGLE, ELLIPSE, TRIANGLE, ERASER, SELECT, UNDO, REDO, CLEAR, WRITE }

private val ICON = 20.dp
private const val SIDE = 24f
private const val LINE = 2f

private fun path(vararg points: Pair<Float, Float>, closed: Boolean = false) = Path().apply {
    moveTo(points[0].first, points[0].second)
    points.drop(1).forEach { lineTo(it.first, it.second) }
    if (closed) close()
}

@Composable
internal fun InkIconImage(icon: InkIcon) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(ICON)) {
        scale(size.width / SIDE, pivot = Offset.Zero) {
            val line = Stroke(LINE, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (icon) {
                InkIcon.RECTANGLE -> drawRect(color, Offset(4f, 6f), Size(16f, 12f), style = line)

                InkIcon.ELLIPSE -> drawOval(color, Offset(3f, 5f), Size(18f, 14f), style = line)

                InkIcon.SELECT -> drawRect(
                    color,
                    Offset(4f, 4f),
                    Size(16f, 16f),
                    style = Stroke(LINE, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f))),
                )

                else -> paths(icon).forEach { drawPath(it, color, style = line) }
            }
            if (icon == InkIcon.HIGHLIGHTER) marker(color)
        }
    }
}

private fun DrawScope.marker(color: androidx.compose.ui.graphics.Color) {
    drawLine(color, Offset(3f, 21f), Offset(21f, 21f), 4f)
}

private fun paths(icon: InkIcon): List<Path> = when (icon) {
    InkIcon.PEN, InkIcon.WRITE -> listOf(
        path(4f to 20f, 5f to 15f, 16f to 4f, 20f to 8f, 9f to 19f, closed = true),
        path(14f to 6f, 18f to 10f),
    )

    InkIcon.HIGHLIGHTER -> listOf(path(7f to 16f, 7f to 12f, 15f to 3f, 20f to 8f, 11f to 16f, closed = true))

    InkIcon.TRIANGLE -> listOf(path(12f to 4f, 21f to 19f, 3f to 19f, closed = true))

    InkIcon.ERASER -> listOf(
        path(4f to 15f, 14f to 5f, 20f to 11f, 11f to 20f, 9f to 20f, closed = true),
        path(9f to 10f, 15f to 16f),
        path(11f to 20f, 21f to 20f),
    )

    InkIcon.UNDO -> listOf(
        path(9f to 5f, 4f to 10f, 9f to 15f),
        path(4f to 10f, 16f to 10f, 20f to 13f, 20f to 19f),
    )

    InkIcon.REDO -> listOf(
        path(15f to 5f, 20f to 10f, 15f to 15f),
        path(20f to 10f, 8f to 10f, 4f to 13f, 4f to 19f),
    )

    InkIcon.CLEAR -> listOf(
        path(4f to 7f, 20f to 7f),
        path(9f to 7f, 9f to 4f, 15f to 4f, 15f to 7f),
        path(6f to 7f, 7f to 20f, 17f to 20f, 18f to 7f),
    )

    else -> emptyList()
}
