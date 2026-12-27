/*
 * Filename: ImportRows.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.PreviewRow
import com.luk3rr.mind.core.contract.RowStatus
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.controls.textColumn
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private val CHECK_WIDTH = 56.dp
private val LINE_WIDTH = 48.dp
private val TEXT_WIDTH = 200.dp
private val TOPIC_WIDTH = 110.dp
private val STATUS_WIDTH = 80.dp

/** The rows of the file, as they would be imported; a repeated one can be taken in all the same. */
@Composable
internal fun ImportRows(model: ImportModel) {
    val columns = listOf(
        TableColumn<PreviewRow>("Incluir", CHECK_WIDTH, primary = true, leading = true) { row ->
            if (row.status == RowStatus.DUPLICATE) {
                Checkbox(
                    row.line in model.included,
                    { model.toggle(row.line) },
                    Modifier.testTag("import-include-${row.line}"),
                )
            }
        },
        textColumn("Linha", LINE_WIDTH, numeric = true, primary = true) { it.line.toString() },
        TableColumn("Texto", TEXT_WIDTH, grow = 1f, primary = true) { Content(it) },
        textColumn("Tópico", TOPIC_WIDTH) { row ->
            row.topic?.let { it + if (row.topicIsNew) " (novo)" else "" } ?: "—"
        },
        TableColumn("Situação", STATUS_WIDTH, primary = true) { Status(it.status) },
    )
    Card(Modifier.fillMaxWidth()) {
        DataTable(
            columns,
            model.rows,
            { it.line },
            Modifier.padding(vertical = Space.xs),
            rowTag = { "import-row-${it.line}" },
        )
    }
}

@Composable
private fun Content(row: PreviewRow) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(vertical = Space.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(row.text)
        row.problem?.let {
            val color = if (row.status == RowStatus.ERROR) colors.error else colors.onSurfaceVariant
            Text(it, style = MaterialTheme.typography.bodySmall, color = color)
        }
        row.warning?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
    }
}

@Composable
private fun Status(status: RowStatus) {
    val palette = LocalPalette.current
    val color = when (status) {
        RowStatus.VALID -> palette.success
        RowStatus.ERROR -> palette.danger
        RowStatus.DUPLICATE -> palette.warning
    }
    Pill(statusText(status), color)
}
