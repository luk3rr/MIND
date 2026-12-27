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

/** Below this width a table with no room for its main text stacks its rows instead of squeezing it. */
private val STACKS_BELOW = 600.dp

/**
 * One column of a [DataTable]. [width] is the room it needs with letters of the normal size, and [grow] its share of
 * what is left over, or of what is missing. Numbers are [numeric] and line up on the right; [primary] columns stay
 * however narrow the window is. A column that [fit]s is never narrower than its content written in one line. In a
 * stacked row a [leading] column, such as the one that marks the row, stays beside the text, and a [wide] one, such as
 * a bar, takes a line of its own, after its title.
 */
class TableColumn<T>(
    val title: String,
    val width: Dp,
    val grow: Float = 0f,
    val numeric: Boolean = false,
    val primary: Boolean = false,
    val fit: Boolean = false,
    val leading: Boolean = false,
    val wide: Boolean = false,
    val cell: @Composable (T) -> Unit,
)

/** The columns that are shown, how wide each one is, and the ones that are left to be opened. */
internal class TableLayout<T>(
    val shown: List<TableColumn<T>>,
    val widths: List<Dp>,
    val hidden: List<TableColumn<T>>,
    /** Whether the rows open even when no column is left out. */
    private val opens: Boolean = false,
    /** The column whose text takes a line of its own, when the rows are stacked. */
    val main: TableColumn<T>? = null,
) {
    val total: Dp
        get() = widths.fold(0.dp) { sum, width -> sum + width } + COLUMN_GAP * (widths.size + 1) +
            if (hidden.isEmpty() && !opens) 0.dp else EXPANDER_WIDTH + COLUMN_GAP
}

/**
 * Fits [columns] in the room there is: while they do not fit, the last one that is not primary leaves the header and
 * opens under the row that is pressed, so nothing is ever out of sight to the side. When that is not enough and the
 * window is narrow, the rows stack: the main text on top and the other columns under it, so the text is never squeezed.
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
    val main = mainOf(shown)
    val shares = shown.fold(0f) { sum, column -> sum + column.grow }
    return when {
        spare < 0.dp && available < STACKS_BELOW && main != null ->
            TableLayout(shown, natural.widths, hidden, opens, main)

        shares == 0f -> natural

        else -> {
            val widths = shown.map { (needed(it) + spare * (it.grow / shares)).coerceAtLeast(NARROWEST_COLUMN) }
            TableLayout(shown, widths, hidden, opens)
        }
    }
}

/**
 * The column that names each row: the first of the primary running text that grows the most or, with none that grows,
 * the first of the primary running text.
 */
private fun <T> mainOf(columns: List<TableColumn<T>>): TableColumn<T>? =
    columns.filter { it.primary && !it.numeric && !it.fit && !it.leading }.maxByOrNull { it.grow }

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
            // A stacked row has no columns to head.
            if (layout.main == null) {
                TableHeader(layout)
                HorizontalDivider(color = line)
            }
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
