/*
 * Filename: RunsTable.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.core.text.fineDollars
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.actionColumn
import com.luk3rr.mind.ui.controls.textColumn
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private const val DATE_AND_MINUTES = 16
private val SOURCE_WIDTH = 170.dp
private val DATE_WIDTH = 92.dp
private val KIND_WIDTH = 100.dp
private val STATUS_WIDTH = 110.dp
private val ITEMS_WIDTH = 52.dp
private val COST_WIDTH = 108.dp
private val ACTION_WIDTH = 120.dp

/** What the rows of the table of generations need to act on them. */
internal class RunHandlers(val model: GerarModel, val canWrite: Boolean, val review: (RunView) -> Unit)

/** The generations, one in each row. */
@Composable
internal fun RunsTable(runs: List<RunView>, handlers: RunHandlers) {
    val columns = listOf(
        TableColumn<RunView>("Origem", SOURCE_WIDTH, grow = 1f, primary = true) { Source(handlers.model, it) },
        textColumn("Data", DATE_WIDTH) { it.createdAt.take(DATE_AND_MINUTES).replace('T', ' ') },
        textColumn("Tipo", KIND_WIDTH) { runKindLabel(it) },
        TableColumn("Situação", STATUS_WIDTH, primary = true) { Status(it) },
        textColumn("Itens", ITEMS_WIDTH, numeric = true, primary = true) { "${it.generated}/${it.requested}" },
        textColumn("Custo", COST_WIDTH, numeric = true) { fineDollars(it.costUsd) },
        actionColumn(ACTION_WIDTH) { Act(it, handlers) },
    )
    Card(Modifier.fillMaxWidth()) {
        DataTable(columns, runs, { it.id }, Modifier.padding(vertical = Space.xs), rowTag = { "generation-${it.id}" })
    }
}

/** What the run was made from and, under it, what went wrong with it. */
@Composable
private fun Source(model: GerarModel, run: RunView) {
    var why by remember { mutableStateOf(false) }
    Column(Modifier.padding(vertical = Space.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(sourceText(model, run))
        val small = MaterialTheme.typography.bodySmall
        run.errorDetail?.let { Text(it, style = small, color = MaterialTheme.colorScheme.error) }
        shortfallText(run)?.let {
            Text(
                it,
                Modifier.testTag("generation-notes-${run.id}"),
                style = small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (run.discardLog.isNotEmpty()) {
            TextButton({ why = !why }, Modifier.testTag("generation-why-${run.id}")) { Text("Por que não completou?") }
            if (why) run.discardLog.forEach { Text("${reasonText(it.reason)} — “${it.front}”", style = small) }
        }
    }
}

@Composable
private fun Status(run: RunView) {
    val palette = LocalPalette.current
    val color = when (run.status) {
        "done" -> palette.success
        "queued", "running" -> palette.info
        "cancelled" -> palette.muted
        "partial" -> palette.warning
        else -> palette.danger
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Pill(runStatusLabel(run), color, Modifier.testTag("generation-status-${run.id}"))
        run.progress?.takeIf { run.active }?.let { ProgressBar(it.toFloat()) }
    }
}

@Composable
private fun Act(run: RunView, handlers: RunHandlers) {
    val scope = rememberCoroutineScope()
    if (run.active) {
        OutlinedButton(
            { scope.launch { handlers.model.cancel(run.id) } },
            Modifier.testTag("generation-cancel-${run.id}"),
            enabled = handlers.canWrite,
        ) { Text("Cancelar") }
    } else {
        OutlinedButton({ handlers.review(run) }, Modifier.testTag("generation-review-${run.id}")) {
            Text(reviewLabel(run))
        }
    }
}

private fun reviewLabel(run: RunView) = when {
    run.pending > 0 -> "Revisar (${run.pending})"
    run.generated > 0 -> "Revisado"
    else -> "Revisar"
}

/** What a run was generated from: a material and its pages, or the training of a topic. */
private fun sourceText(model: GerarModel, run: RunView): String {
    if (run.materialId == null && run.topicId != null) {
        return "Treino: " + (model.topics.firstOrNull { it.id == run.topicId }?.name ?: run.topicId.toString())
    }
    val title = model.materials.firstOrNull { it.id == run.materialId }?.title ?: "material removido"
    return "$title · ${pagesText(run.pageFrom, run.pageTo)}"
}
