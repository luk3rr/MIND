/*
 * Filename: DataTable.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private val NARROWEST_COLUMN = 40.dp
internal val COLUMN_GAP = Space.m
internal const val STRIPE = 0.35f

/**
 * One column of a [DataTable]. [width] is the room it needs with letters of the normal size, and [grow] its share of
 * what is left over, or of what is missing. Numbers are [numeric] and line up on the right; [primary] columns stay
 * however narrow the window is. A column that [fit]s is never narrower than its content written in one line.
 */
class TableColumn<T>(
    val title: String,
    val width: Dp,
    val grow: Float = 0f,
    val numeric: Boolean = false,
    val primary: Boolean = false,
    val fit: Boolean = false,
    val cell: @Composable (T) -> Unit,
)

/** The columns that are shown, how wide each one is, and the ones that are left to be opened. */
internal class TableLayout<T>(
    val shown: List<TableColumn<T>>,
    val widths: List<Dp>,
    val hidden: List<TableColumn<T>>,
    /** Whether the rows open even when no column is left out. */
    private val opens: Boolean = false,
) {
    val total: Dp
        get() = widths.fold(0.dp) { sum, width -> sum + width } + COLUMN_GAP * (widths.size + 1) +
            if (hidden.isEmpty() && !opens) 0.dp else EXPANDER_WIDTH + COLUMN_GAP
}

/**
 * Fits [columns] in the room there is: while they do not fit, the last one that is not primary leaves the header and
 * opens under the row that is pressed, so nothing is ever out of sight to the side.
 */
internal fun <T> layoutOf(
    columns: List<TableColumn<T>>,
    available: Dp,
    textScale: Float = 1f,
    opens: Boolean = false,
    fitted: Map<Int, Dp> = emptyMap(),
): TableLayout<T> {
    fun needed(column: TableColumn<T>) = maxOf(column.width * textScale, fitted[columns.indexOf(column)] ?: 0.dp)
    var shown = columns
    var hidden = emptyList<TableColumn<T>>()
    var natural = TableLayout(shown, shown.map(::needed), hidden, opens)
    while (natural.total > available) {
        val leaving = shown.lastOrNull { !it.primary } ?: break
        shown = shown - leaving
        hidden = columns.filter { it !in shown }
        natural = TableLayout(shown, shown.map(::needed), hidden, opens)
    }
    val spare = available - natural.total
    val shares = shown.fold(0f) { sum, column -> sum + column.grow }
    if (shares == 0f) return natural
    val widths = shown.map { (needed(it) + spare * (it.grow / shares)).coerceAtLeast(NARROWEST_COLUMN) }
    return TableLayout(shown, widths, hidden, opens)
}

/**
 * Data to be compared, one thing in each row and one fact in each column, under a header. [rowKey] tells the rows apart
 * and [rowTag] names them for tests. With [detail], every row opens to show it. A row that [onRow] answers for does
 * that when pressed, and opens only by its arrow.
 */
@Composable
fun <T> DataTable(
    columns: List<TableColumn<T>>,
    rows: List<T>,
    rowKey: (T) -> Any,
    modifier: Modifier = Modifier,
    rowTag: (T) -> String? = { null },
    detail: (@Composable (T) -> Unit)? = null,
    onRow: (T) -> (() -> Unit)? = { null },
) {
    val line = LocalPalette.current.line
    val textScale = letterScale()
    // What the content of the columns that fit turned out to need, by their place; it is measured with the letters.
    val fitted = remember(textScale, LocalDensity.current) { mutableStateMapOf<Int, Dp>() }
    val needs = { column: TableColumn<T>, width: Dp ->
        val place = columns.indexOf(column)
        if (width > (fitted[place] ?: 0.dp)) fitted[place] = width
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val layout = layoutOf(columns, maxWidth, textScale, detail != null, fitted)
        Column(Modifier.fillMaxWidth()) {
            TableHeader(layout)
            HorizontalDivider(color = line)
            rows.forEachIndexed { index, row ->
                key(rowKey(row)) {
                    val striped = LocalPalette.current.raised.copy(alpha = STRIPE)
                    val fill = if (index % 2 == 1) Modifier.background(striped) else Modifier
                    TableRow(layout, row, fill.fillMaxWidth(), rowTag(row), detail, onRow(row), needs)
                }
            }
        }
    }
}
