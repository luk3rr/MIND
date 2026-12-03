/*
 * Filename: ImportScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.PreviewRow
import com.luk3rr.mind.core.contract.RowFilter
import com.luk3rr.mind.core.contract.RowStatus
import com.luk3rr.mind.core.importing.ImportKind
import com.luk3rr.mind.core.importing.TemplateFormat
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val EXTENSIONS = listOf("csv", "xlsx", "zip")

private fun statusText(status: RowStatus) = when (status) {
    RowStatus.VALID -> "Válida"
    RowStatus.ERROR -> "Erro"
    RowStatus.DUPLICATE -> "Repetida"
}

private fun filterText(filter: RowFilter) = when (filter) {
    RowFilter.ALL -> "Todas"
    RowFilter.VALID -> "Válidas"
    RowFilter.ERROR -> "Com erro"
    RowFilter.DUPLICATE -> "Repetidas"
}

/**
 * The import of a spreadsheet: choose the file, see what it says row by row, and confirm. [back] names the screen it
 * returns to; [onShowImported], where there is a list to show them in, takes the person to what was just imported.
 */
@Composable
fun ImportScreen(model: ImportModel, back: String = "‹ Revisão", onShowImported: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton({ scope.launch { model.close() } }, Modifier.testTag("import-back")) { Text(back) }
        Text(
            "Importar planilha",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
        model.notice?.let { Notice(it, MaterialTheme.colorScheme.primary, Modifier.testTag("import-notice")) }
        model.outcome?.let {
            Outcome(it)
            if (onShowImported != null && it.imported > 0) {
                Button(onShowImported, Modifier.heightIn(min = TOUCH_TARGET).testTag("import-show")) {
                    Text("Ver os importados")
                }
            }
        }
        if (model.preview == null) Start(model, scope) else Preview(model, scope)
    }
}

@Composable
private fun Start(model: ImportModel, scope: CoroutineScope) {
    val chooser = LocalFileChooser.current
    val saver = LocalFileSaver.current
    Text(
        "Uma linha por item, em .csv ou .xlsx (ou um .zip com a planilha e as imagens que ela cita).",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ImportKind.entries.forEach {
            FilterChip(
                selected = model.kind == it,
                onClick = { model.kind = it },
                label = { Text(if (it == ImportKind.CARD) "Cards" else "Questões") },
                modifier = Modifier.heightIn(min = TOUCH_TARGET).testTag("import-kind-${it.wire}"),
            )
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (saver != null) {
            TemplateFormat.entries.forEach { format ->
                OutlinedButton(
                    { scope.launch { model.saveTemplate(format, saver) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("import-template-${format.wire}"),
                ) { Text("Baixar template (${format.wire.uppercase()})") }
            }
        }
        if (chooser != null) {
            Button(
                { scope.launch { chooser(EXTENSIONS)?.let { model.choose(it) } } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("import-choose"),
            ) { Text("Escolher arquivo") }
        }
    }
}

@Composable
private fun Outcome(outcome: com.luk3rr.mind.core.contract.ImportOutcome) {
    val parts = listOfNotNull(
        "${outcome.imported} itens importados",
        outcome.skippedDuplicates.takeIf { it > 0 }?.let { "$it repetidas deixadas de fora" },
        outcome.skippedErrors.takeIf { it > 0 }?.let { "$it linhas com erro ignoradas" },
        outcome.topicsCreated.takeIf { it > 0 }?.let { "$it tópicos criados" },
        outcome.images?.let { "$it imagens guardadas" },
    )
    Card(Modifier.fillMaxWidth()) {
        Text(parts.joinToString(" · ") + ".", Modifier.padding(16.dp).testTag("import-outcome"))
    }
}

@Composable
private fun Preview(model: ImportModel, scope: CoroutineScope) {
    val preview = model.preview ?: return
    Text(preview.fileName, style = MaterialTheme.typography.titleMedium)
    Text(totalsText(preview), modifier = Modifier.testTag("import-totals"))
    if (preview.newTopics.isNotEmpty()) {
        Text(
            "Tópicos novos: ${preview.newTopics.joinToString(", ")}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("import-topics"),
        )
    }
    preview.totals.missingImages?.takeIf { it > 0 }?.let {
        Text("$it imagens citadas não foram achadas no .zip.", color = MaterialTheme.colorScheme.error)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RowFilter.entries.forEach {
            FilterChip(
                selected = model.filter == it,
                onClick = { scope.launch { model.filterBy(it) } },
                label = { Text(filterText(it)) },
                modifier = Modifier.heightIn(min = TOUCH_TARGET).testTag("import-filter-${it.name.lowercase()}"),
            )
        }
    }
    model.rows.forEach { RowCard(it, model) }
    if (model.rows.size < model.total) {
        OutlinedButton(
            { scope.launch { model.more() } },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("import-more"),
        ) { Text("Mostrar mais (${model.rows.size} de ${model.total})") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            { scope.launch { model.commit() } },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("import-commit"),
            enabled = model.willImport > 0,
        ) { Text("Importar ${model.willImport} itens") }
        OutlinedButton(
            { scope.launch { model.close() } },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("import-cancel"),
        ) { Text("Cancelar") }
    }
}

@Composable
private fun RowCard(row: PreviewRow, model: ImportModel) {
    Card(Modifier.fillMaxWidth().testTag("import-row-${row.line}")) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (row.status == RowStatus.DUPLICATE) {
                Checkbox(row.line in model.included, {
                    model.toggle(row.line)
                }, Modifier.testTag("import-include-${row.line}"))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Linha ${row.line} · ${statusText(row.status)}" +
                        (row.topic?.let { " · $it" + if (row.topicIsNew) " (novo)" else "" } ?: ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(row.text)
                row.problem?.let {
                    Text(
                        it,
                        color = if (row.status ==
                            RowStatus.ERROR
                        ) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                row.warning?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
