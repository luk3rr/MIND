/*
 * Filename: GerarRuns.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import kotlinx.coroutines.launch

private val TOUCH_TARGET = 48.dp
private const val RUNS_SHOWN = 10
private const val DATE_AND_MINUTES = 16

/** The latest generations, each with what it made, why it made less than asked and what it cost. */
@Composable
internal fun RunsList(model: GerarModel, canWrite: Boolean, onReview: (RunView) -> Unit) {
    var shown by remember { mutableStateOf(RUNS_SHOWN) }
    Text("Gerações recentes", style = MaterialTheme.typography.titleLarge)
    if (model.runs.isEmpty()) Text("Nenhuma geração ainda.", Modifier.testTag("generate-no-runs"))
    model.runs.take(shown).forEach { GenerationCard(model, it, canWrite, onReview) }
    if (model.runs.size > shown) {
        OutlinedButton(
            { shown += RUNS_SHOWN },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("generate-more-runs"),
        ) { Text("Mostrar mais") }
    }
}

@Composable
private fun GenerationCard(model: GerarModel, run: RunView, canWrite: Boolean, onReview: (RunView) -> Unit) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth().testTag("generation-${run.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(sourceText(model, run), style = MaterialTheme.typography.titleMedium)
            Text(
                "${run.createdAt.take(DATE_AND_MINUTES).replace('T', ' ')} · ${runKindLabel(run)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "${runStatusLabel(run)} · ${run.generated}/${run.requested} · ${fineDollars(run.costUsd)}",
                Modifier.testTag("generation-status-${run.id}"),
            )
            run.progress?.takeIf { run.active }?.let { done ->
                LinearProgressIndicator({ done.toFloat() }, Modifier.fillMaxWidth())
            }
            run.errorDetail?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            shortfallText(run)?.let { Text(it, Modifier.testTag("generation-notes-${run.id}")) }
            Reasons(run)
            if (run.active) {
                OutlinedButton(
                    { scope.launch { model.cancel(run.id) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("generation-cancel-${run.id}"),
                    enabled = canWrite,
                ) { Text("Cancelar") }
            } else {
                Button(
                    { onReview(run) },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("generation-review-${run.id}"),
                ) { Text(reviewLabel(run)) }
            }
        }
    }
}

@Composable
private fun Reasons(run: RunView) {
    if (run.discardLog.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    TextButton({ open = !open }, Modifier.testTag("generation-why-${run.id}")) { Text("Por que não completou?") }
    if (open) {
        run.discardLog.forEach { Text("${reasonText(it.reason)} — “${it.front}”") }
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

internal fun pagesText(from: Int?, to: Int?): String = when {
    from != null && to != null -> if (from == to) "pág. $from" else "págs. $from–$to"
    from != null -> "a partir da pág. $from"
    to != null -> "até a pág. $to"
    else -> "material inteiro"
}
