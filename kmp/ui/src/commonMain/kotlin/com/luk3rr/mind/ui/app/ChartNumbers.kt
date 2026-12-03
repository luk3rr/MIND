/*
 * Filename: ChartNumbers.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.textColumn

private val DAY_WIDTH = 64.dp
private val VALUE_WIDTH = 80.dp

/** The numbers of a chart, one day in each row. */
@Composable
internal fun ChartNumbers(table: ChartTable, tag: String) {
    val columns = table.header.mapIndexed { index, title ->
        textColumn<List<String>>(
            title,
            if (index == 0) DAY_WIDTH else VALUE_WIDTH,
            grow = if (index == 0) 1f else 0f,
            numeric = index > 0,
            primary = index <= 1,
        ) { it[index] }
    }
    DataTable(columns, table.rows, { it.first() }, rowTag = { "$tag-row-${it.first()}" })
}
