/*
 * Filename: Charts.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val CHART_HEIGHT = 180.dp
private val SWATCH = 12.dp
private val TOUCH_TARGET = 48.dp
private const val HALF = 0.5f

/** One series of a chart: its name in the legend and its color. */
data class ChartSeries(val name: String, val color: Color)

/** One position along the bottom: its short [label], what pointing at it says and one value per series. */
data class ChartColumn(val label: String, val readout: String, val values: List<Float?>)

enum class ChartKind { STACKED_BARS, LINE }

/** What a chart draws; [top] is the value at the upper edge and [topLabel] how it is written. */
data class ChartData(
    val kind: ChartKind,
    val series: List<ChartSeries>,
    val columns: List<ChartColumn>,
    val top: Float,
    val topLabel: String,
)

/** The same numbers as text, for who cannot or does not want to read the drawing. */
data class ChartTable(val header: String, val rows: List<String>)

/** The colors of the series, in the order they are used, readable on the theme in use. */
@Composable
internal fun seriesColors(): List<Color> {
    val dark = MaterialTheme.colorScheme.background.luminance() < HALF
    val others = if (dark) {
        listOf(Color(0xFF8BE9FD), Color(0xFFFFB86C), Color(0xFFFF79C6))
    } else {
        listOf(Color(0xFF0277BD), Color(0xFFB35C00), Color(0xFFAD1457))
    }
    return listOf(MaterialTheme.colorScheme.primary) + others
}

/**
 * A card with a chart: its [title], a [hint], the drawing, the column under the pointer (or the last one tapped) and
 * the numbers as a table on request. [tag] names the parts for tests.
 */
@Composable
internal fun ChartBlock(title: String, hint: String?, tag: String, data: ChartData, table: ChartTable) {
    var picked: Int? by remember(data.columns) { mutableStateOf(null) }
    var asTable by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            hint?.let { Text(it, color = muted) }
            if (table.rows.isEmpty()) {
                Text("Sem dados neste período.", Modifier.testTag("$tag-empty"), color = muted)
                return@Column
            }
            if (data.series.size > 1) Legend(data.series)
            Text(data.topLabel, style = MaterialTheme.typography.labelSmall, color = muted)
            Plot(data, "$title. ${table.rows.size} dias com dados.", tag) { picked = it }
            Axis(data.columns)
            Text(
                picked?.let { data.columns.getOrNull(it)?.readout } ?: "Aponte ou toque num dia para ver os números.",
                Modifier.testTag("$tag-readout"),
                color = muted,
            )
            TextButton({ asTable = !asTable }, Modifier.heightIn(min = TOUCH_TARGET).testTag("$tag-table")) {
                Text(if (asTable) "Esconder tabela" else "Ver em tabela")
            }
            if (asTable) {
                Text(table.header, style = MaterialTheme.typography.labelMedium)
                table.rows.forEach { Text(it) }
            }
        }
    }
}

@Composable
private fun Legend(series: List<ChartSeries>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        series.forEach {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(SWATCH).background(it.color))
                Text(it.name, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** The first, middle and last labels; one under every column would not fit. */
@Composable
private fun Axis(columns: List<ChartColumn>) {
    val shown = listOf(0, columns.lastIndex / 2, columns.lastIndex).distinct()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        shown.forEach {
            Text(
                columns[it].label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Plot(data: ChartData, description: String, tag: String, onPick: (Int) -> Unit) {
    val grid = MaterialTheme.colorScheme.outline
    val marked = MaterialTheme.colorScheme.primary.copy(alpha = HIGHLIGHT)
    var picked: Int? by remember(data.columns) { mutableStateOf(null) }
    Canvas(
        Modifier.fillMaxWidth().height(CHART_HEIGHT).testTag("$tag-plot")
            .semantics { contentDescription = description }
            .pointerInput(data.columns) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val x = event.changes.firstOrNull()?.position?.x ?: continue
                        if (event.type == PointerEventType.Press || event.type == PointerEventType.Move) {
                            val index = columnAt(x, size.width.toFloat(), data.columns.size)
                            picked = index
                            onPick(index)
                        }
                    }
                }
            },
    ) {
        drawGrid(grid)
        picked?.let { drawHighlight(it, data.columns.size, marked) }
        when (data.kind) {
            ChartKind.STACKED_BARS -> drawBars(data)
            ChartKind.LINE -> drawLines(data)
        }
    }
}

private const val HIGHLIGHT = 0.15f
