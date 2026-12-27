/*
 * Filename: DataTableRows.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.app.openIcon
import com.luk3rr.mind.ui.theme.Space

internal val EXPANDER_WIDTH = 20.dp
private const val UPSIDE_DOWN = 180f

@Composable
internal fun <T> TableHeader(layout: TableLayout<T>) {
    Row(
        Modifier.padding(horizontal = COLUMN_GAP, vertical = Space.s),
        horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP),
        verticalAlignment = Alignment.Bottom,
    ) {
        layout.shown.forEachIndexed { index, column ->
            Text(
                column.title.uppercase(),
                Modifier.width(layout.widths[index]),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = if (column.numeric) TextAlign.End else TextAlign.Start,
            )
        }
    }
}

@Composable
internal fun <T> TableRow(
    layout: TableLayout<T>,
    row: T,
    modifier: Modifier,
    tag: String?,
    detail: (@Composable (T) -> Unit)? = null,
    onPress: (() -> Unit)? = null,
    needs: (TableColumn<T>, Dp) -> Unit = { _, _ -> },
) {
    var open by remember { mutableStateOf(false) }
    val expands = layout.hidden.isNotEmpty() || detail != null
    val press = onPress ?: { open = !open }.takeIf { expands }
    val pressed = if (press != null) modifier.clickable(onClick = press) else modifier
    // A row with an ActionMenu has it as its context menu too.
    ContextMenuArea {
        Column(if (tag == null) pressed else pressed.testTag(tag)) {
            val expander: @Composable () -> Unit = {
                if (expands) {
                    Icon(
                        openIcon,
                        contentDescription = if (open) "Ver menos" else "Ver mais",
                        Modifier.size(EXPANDER_WIDTH)
                            .then(if (onPress != null) Modifier.clickable { open = !open } else Modifier)
                            .rotate(if (open) UPSIDE_DOWN else 0f),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (layout.main == null) Line(layout, row, needs, expander) else Stacked(layout, row, expander)
            if (open && layout.hidden.isNotEmpty()) Details(layout.hidden, row)
            if (open) detail?.invoke(row)
        }
    }
}

/** The row of a table that fits: one cell under each column. */
@Composable
private fun <T> Line(
    layout: TableLayout<T>,
    row: T,
    needs: (TableColumn<T>, Dp) -> Unit,
    expander: @Composable () -> Unit,
) {
    Row(
        Modifier.heightIn(min = TOUCH_TARGET).padding(horizontal = COLUMN_GAP, vertical = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        layout.shown.forEachIndexed { index, column ->
            Box(
                Modifier.width(layout.widths[index]),
                contentAlignment = if (column.numeric) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                if (column.fit) {
                    Box(Modifier.reportingWidth { needs(column, it) }) { Cell(column, row) }
                } else {
                    Cell(column, row)
                }
            }
        }
        expander()
    }
}

/** Tells [report] how wide the content would be in one line, whatever room it is given. */
private fun Modifier.reportingWidth(report: (Dp) -> Unit) = layout { measurable, constraints ->
    report(measurable.maxIntrinsicWidth(constraints.maxHeight).toDp())
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@Composable
internal fun <T> Cell(column: TableColumn<T>, row: T) {
    val style = MaterialTheme.typography.bodyMedium
    // Digits of the same width, so that numbers of different rows line up.
    ProvideTextStyle(if (column.numeric) style.copy(fontFeatureSettings = "tnum") else style) { column.cell(row) }
}

/** The columns a narrow window left out, each one after its title. */
@Composable
private fun <T> Details(columns: List<TableColumn<T>>, row: T) {
    FlowRow(
        Modifier.padding(start = COLUMN_GAP, end = COLUMN_GAP, bottom = Space.s),
        horizontalArrangement = Arrangement.spacedBy(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        columns.forEach { column ->
            Column {
                if (column.title.isNotEmpty()) {
                    Text(
                        column.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Cell(column, row)
            }
        }
    }
}
