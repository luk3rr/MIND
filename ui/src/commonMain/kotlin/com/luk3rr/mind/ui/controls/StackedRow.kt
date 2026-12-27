/*
 * Filename: StackedRow.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.luk3rr.mind.ui.theme.Space

/** Whether the cell is in a stacked row, where there is room for less. */
val LocalStackedRow = staticCompositionLocalOf { false }

/** A row of a narrow table: the main text on the whole width, and the other columns that are shown under it. */
@Composable
internal fun <T> Stacked(layout: TableLayout<T>, row: T, expander: @Composable () -> Unit) {
    val main = layout.main ?: return
    CompositionLocalProvider(LocalStackedRow provides true) {
        Row(
            Modifier.heightIn(min = TOUCH_TARGET).padding(horizontal = COLUMN_GAP, vertical = Space.xs),
            horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            layout.shown.forEachIndexed { index, column ->
                if (column.leading) Box(Modifier.width(layout.widths[index])) { Cell(column, row) }
            }
            Column(Modifier.weight(1f)) {
                Box(Modifier.padding(top = Space.xs)) { Cell(main, row) }
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    layout.shown.filter { it !== main && !it.leading }.forEach { Fact(it, row) }
                }
            }
            expander()
        }
    }
}

/** A value under the main text; a number is written after the title of its column, which has no header here. */
@Composable
private fun <T> Fact(column: TableColumn<T>, row: T) {
    Row(
        if (column.wide) Modifier.fillMaxWidth() else Modifier,
        horizontalArrangement = Arrangement.spacedBy(if (column.wide) Space.s else Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (column.numeric && column.title.isNotEmpty()) {
            Text(
                column.title,
                // By the first line of a wide cell, which may have another under it.
                if (column.wide) Modifier.alignByBaseline() else Modifier,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (column.wide) Box(Modifier.weight(1f).alignByBaseline()) { Cell(column, row) } else Cell(column, row)
    }
}
