/*
 * Filename: CallsTable.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.CostLine
import com.luk3rr.mind.core.text.dollars
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.textColumn

private const val DATE_CHARS = 10
private val DATE_WIDTH = 90.dp
private val USE_WIDTH = 100.dp
private val MODEL_WIDTH = 140.dp
private val TOKENS_WIDTH = 80.dp
private val COST_WIDTH = 108.dp

/** The paid calls, one in each row. */
@Composable
internal fun CallsTable(calls: List<CostLine>) {
    val columns = listOf(
        textColumn<CostLine>("Data", DATE_WIDTH, primary = true) { it.at.take(DATE_CHARS) },
        textColumn("Uso", USE_WIDTH, grow = 1f, primary = true) { it.purpose },
        textColumn("Modelo", MODEL_WIDTH, grow = 1f) { it.model },
        textColumn("Tokens", TOKENS_WIDTH, numeric = true) { "${it.promptTokens + it.completionTokens}" },
        textColumn("US$", COST_WIDTH, numeric = true, primary = true) { dollars(it.costUsd) },
    )
    DataTable(columns, calls, { it })
}
