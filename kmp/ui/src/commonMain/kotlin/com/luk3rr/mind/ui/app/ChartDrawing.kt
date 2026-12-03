/*
 * Filename: ChartDrawing.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

private const val GRID_LINES = 4

/** The part of its slot a bar fills, leaving a gap between days. */
private const val BAR_SHARE = 0.7f
private val LINE_WIDTH = 2.dp
private val DOT = 3.dp

/** The column of a chart [width] pixels wide, with [count] columns, that holds the horizontal position [x]. */
fun columnAt(x: Float, width: Float, count: Int): Int {
    if (count <= 0 || width <= 0f) return 0
    return (x / width * count).toInt().coerceIn(0, count - 1)
}

internal fun DrawScope.drawGrid(color: Color) {
    repeat(GRID_LINES + 1) {
        val y = size.height * it / GRID_LINES
        drawLine(color, Offset(0f, y), Offset(size.width, y))
    }
}

internal fun DrawScope.drawHighlight(index: Int, count: Int, color: Color) {
    val slot = size.width / count
    drawRect(color, Offset(slot * index, 0f), Size(slot, size.height))
}

internal fun DrawScope.drawBars(data: ChartData) {
    val slot = size.width / data.columns.size
    val width = slot * BAR_SHARE
    data.columns.forEachIndexed { index, column ->
        var base = size.height
        column.values.forEachIndexed { series, value ->
            val height = (value ?: 0f) / data.top * size.height
            if (height > 0f) {
                base -= height
                drawRect(
                    data.series[series].color,
                    Offset(slot * index + (slot - width) / 2, base),
                    Size(width, height),
                )
            }
        }
    }
}

/** One line per series through the days that have a value; a day without one does not break it. */
internal fun DrawScope.drawLines(data: ChartData) {
    val slot = size.width / data.columns.size
    data.series.forEachIndexed { series, entry ->
        val points = data.columns.mapIndexedNotNull { index, column ->
            column.values.getOrNull(series)?.let {
                Offset(slot * index + slot / 2, size.height - it / data.top * size.height)
            }
        }
        points.zipWithNext { from, to -> drawLine(entry.color, from, to, LINE_WIDTH.toPx(), StrokeCap.Round) }
        points.forEach { drawCircle(entry.color, DOT.toPx(), it) }
    }
}
