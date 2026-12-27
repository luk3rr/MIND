/*
 * Filename: TableColumns.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp

/** A column that only writes a text of each row. */
fun <T> textColumn(
    title: String,
    width: Dp,
    grow: Float = 0f,
    numeric: Boolean = false,
    primary: Boolean = false,
    of: (T) -> String,
): TableColumn<T> = TableColumn(title, width, grow, numeric, primary) { Text(of(it)) }

/**
 * The column of the buttons of each row. It is at least [width], and as wide as the widest of them needs to be written
 * in one line: the columns that grow give up the room.
 */
fun <T> actionColumn(width: Dp, cell: @Composable (T) -> Unit): TableColumn<T> =
    TableColumn("", width, primary = true, fit = true, cell = cell)
