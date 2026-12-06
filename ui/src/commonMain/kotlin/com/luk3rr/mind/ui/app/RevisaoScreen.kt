/*
 * Filename: RevisaoScreen.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions") // one small composable per part of the review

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.BulkAction
import com.luk3rr.mind.core.contract.ItemStatus
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What a generation made, as the person knows it. */
internal fun runKindLabel(run: RunView) = when (run.kind) {
    "card" -> "Cards"
    "question" -> "Questões"
    else -> run.kind
} + " · " + subtypeLabel(run.subtype)

internal fun subtypeLabel(subtype: String) = when (subtype) {
    "qa" -> "pergunta e resposta"
    "cloze" -> "lacuna"
    "compare" -> "comparativo"
    "true_false" -> "verdadeiro ou falso"
    "multiple_choice" -> "múltipla escolha"
    "multiple_choice_4" -> "múltipla escolha (4)"
    "multiple_choice_5" -> "múltipla escolha (5)"
    "calculation_4" -> "cálculo (4 alternativas)"
    "calculation_5" -> "cálculo (5 alternativas)"
    "certo_errado" -> "certo ou errado"
    else -> subtype
}

/** Where a generation is: still going, done, stopped by the person or stopped early. */
internal fun runStatusLabel(run: RunView) = when (run.status) {
    "queued" -> "Na fila"
    "running" -> "Gerando" + (run.progress?.let { " (${(it * PERCENT).toInt()}%)" } ?: "")
    "done" -> "Concluída"
    "cancelled" -> "Cancelada"
    "partial" -> "Parou antes do fim"
    else -> run.status
}

private const val PERCENT = 100

internal fun statusLabel(status: String) = when (status) {
    "draft" -> "Rascunho"
    "approved" -> "Aprovado"
    "discarded" -> "Descartado"
    else -> status
}

/** The review: the generations, and for each one the items to approve, discard, edit and move in bulk. */
@Composable
fun RevisaoScreen(model: RevisaoModel, novo: NovoItemModel, importer: ImportModel, canWrite: Boolean) {
    // Asked again on every visit: generations may have been made since the last one.
    LaunchedEffect(model) { model.load() }
    if (importer.active) {
        ImportScreen(importer)
        return
    }
    when (val view = model.view) {
        ReviewView.Runs -> Runs(model, novo, importer, canWrite)
        is ReviewView.Items -> Items(model, view.run, canWrite)
    }
}

@Composable
private fun Runs(model: RevisaoModel, novo: NovoItemModel, importer: ImportModel, canWrite: Boolean) {
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Revisão",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
        novo.created?.let { Notice(it, MaterialTheme.colorScheme.primary, Modifier.testTag("novo-created")) }
        if (canWrite) {
            Button(
                { scope.launch { novo.start() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("novo-open"),
            ) { Text("Novo item") }
            if (LocalFileChooser.current != null) {
                OutlinedButton(
                    importer::open,
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("import-open"),
                ) { Text("Importar planilha") }
            }
        }
        if (model.loaded && model.runs.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    "Nenhuma geração ainda. Gere cards ou questões na seção Gerar.",
                    Modifier.padding(24.dp).testTag("review-empty"),
                )
            }
        }
        ListSearch(model.runsPosition, model.runs.size, "Buscar nas gerações", "runs-search")
        val slice = model.runSlice()
        slice.items.forEach { run -> RunCard(run) { scope.launch { model.open(run) } } }
        Pager(model.runsPosition, slice)
    }
    if (novo.open) NovoItemDialog(novo)
}

@Composable
private fun RunCard(run: RunView, onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth().testTag("run-${run.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Geração ${run.id} · ${runKindLabel(run)}", style = MaterialTheme.typography.titleMedium)
            Text(
                "${runStatusLabel(run)} · ${run.generated} gerados · ${run.approved} aprovados · " +
                    "${run.discardedReview} descartados na revisão",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                if (run.pending == 0) "Nada a revisar" else "${run.pending} para revisar",
                color = if (run.pending == 0) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.testTag("pending-${run.id}"),
            )
            Button(onOpen, Modifier.heightIn(min = TOUCH_TARGET).testTag("open-run-${run.id}")) { Text("Revisar") }
        }
    }
}

@Composable
private fun Items(model: RevisaoModel, run: RunView, canWrite: Boolean) {
    val scope = rememberCoroutineScope()
    val list = model.list ?: return
    var editing: ReviewItem? by remember { mutableStateOf(null) }
    var topicDialog by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(model::back, Modifier.testTag("review-back")) { Text("‹ Revisão") }
        Text(
            "Geração ${run.id} · ${runKindLabel(run)}",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
        model.notice?.let { Notice(it, MaterialTheme.colorScheme.primary, Modifier.testTag("review-notice")) }
        StatusFilter(model, list.counts, scope)
        if (canWrite && list.counts.draft > 0) {
            Button(
                { scope.launch { model.approveAll() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("approve-all"),
            ) {
                Text(if (list.counts.draft == 1) "Aprovar o rascunho" else "Aprovar os ${list.counts.draft} rascunhos")
            }
        }
        if (canWrite) BulkBar(model, scope) { topicDialog = true }
        if (list.items.isEmpty()) {
            Text("Nenhum item aqui.", Modifier.testTag("no-items"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ListSearch(model.itemsPosition, list.items.size, "Buscar nos itens", "review-search")
        val slice = model.itemSlice()
        slice.items.forEach { ItemCard(it, model, canWrite, scope) { item -> editing = item } }
        Pager(model.itemsPosition, slice)
    }
    editing?.let { item ->
        EditDialog(item, { model.edit(item, it) }, { editing = null }, saved = { model.saved(item.id) })
    }
    if (topicDialog) TopicDialog({ model.bulk(BulkAction.TOPIC, it) }) { topicDialog = false }
    model.source?.let { SourceDialog(it, model::closeSource) }
}

@Composable
private fun StatusFilter(
    model: RevisaoModel,
    counts: com.luk3rr.mind.core.contract.ReviewCounts,
    scope: CoroutineScope,
) {
    val options = listOf(
        ItemStatus.DRAFT to "Rascunhos (${counts.draft})",
        ItemStatus.APPROVED to "Aprovados (${counts.approved})",
        ItemStatus.DISCARDED to "Descartados (${counts.discarded})",
        null to "Todos",
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (status, label) ->
            FilterChip(
                selected = model.filter == status,
                onClick = { scope.launch { model.filterBy(status) } },
                label = { Text(label) },
                modifier = Modifier.heightIn(
                    min = TOUCH_TARGET,
                ).testTag("status-${status?.name?.lowercase() ?: "all"}"),
            )
        }
    }
}

@Composable
private fun BulkBar(model: RevisaoModel, scope: CoroutineScope, onTopic: () -> Unit) {
    val count = model.selected.size
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            model::selectAll,
            Modifier.heightIn(min = TOUCH_TARGET).testTag("select-all"),
        ) { Text("Selecionar todos") }
        if (count > 0) {
            Text(if (count == 1) "1 selecionado" else "$count selecionados", Modifier.testTag("selected-count"))
            BulkButton("Aprovar", "bulk-approve") { scope.launch { model.bulk(BulkAction.APPROVE) } }
            BulkButton("Descartar", "bulk-discard") { scope.launch { model.bulk(BulkAction.DISCARD) } }
            BulkButton("Restaurar", "bulk-restore") { scope.launch { model.bulk(BulkAction.RESTORE) } }
            BulkButton("Tópico…", "bulk-topic", onTopic)
            TextButton(model::clearSelection, Modifier.heightIn(min = TOUCH_TARGET).testTag("bulk-clear")) {
                Text("Limpar")
            }
        }
    }
}

@Composable
private fun BulkButton(label: String, tag: String, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text(label) }
}

@Composable
private fun ItemCard(
    item: ReviewItem,
    model: RevisaoModel,
    canWrite: Boolean,
    scope: CoroutineScope,
    onEdit: (ReviewItem) -> Unit,
) {
    Card(Modifier.fillMaxWidth().testTag("item-${item.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canWrite) {
                    Checkbox(item.id in model.selected, {
                        model.toggle(item.id)
                    }, Modifier.testTag("select-${item.id}"))
                }
                Text(
                    statusLabel(item.status) + (if (item.edited) " · editado" else "") +
                        " · ${subtypeLabel(item.subtype)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("item-status-${item.id}"),
                )
            }
            val question = item.kind == "question"
            Text(item.front, style = MaterialTheme.typography.titleSmall)
            Pictures(item.images, if (question) "statement" else "front")
            if (question) {
                Options(item)
            } else {
                Text(item.back)
                Pictures(item.images, "back")
            }
            val where = listOfNotNull(item.sourceTitle.ifEmpty { null }, item.sourcePage?.let { "página $it" })
            if (where.isNotEmpty()) {
                Text(
                    "Fonte: " + where.joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SeeInPdf(item.pdfSource?.let { ReaderTarget(it.materialId, it.page, it.quote) }, "see-pdf-item-${item.id}")
            item.topic?.let { Text("Tópico: $it", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            ItemActions(item, model, canWrite, scope, onEdit)
        }
    }
}

@Composable
private fun Options(item: ReviewItem) {
    item.options.forEach {
        val right = it.key == item.answer
        Text(
            "${it.key}) ${it.text}" + if (right) "  ✓ correta" else "",
            color = if (right) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        Pictures(item.images, "option.${it.key}", Modifier.padding(start = 16.dp))
        Text(it.why, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp))
    }
    if (item.back.isNotBlank()) Text("Comentário: ${item.back}")
    Pictures(item.images, "explanation")
}

@Composable
private fun ItemActions(
    item: ReviewItem,
    model: RevisaoModel,
    canWrite: Boolean,
    scope: CoroutineScope,
    onEdit: (ReviewItem) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (item.chunkId != null) {
            OutlinedButton(
                { scope.launch { model.showSource(item) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("source-${item.id}"),
            ) { Text("Ver trecho") }
        }
        if (!canWrite) return@FlowRow
        when (item.status) {
            "draft" -> {
                Button(
                    { scope.launch { model.approve(item.id) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("approve-${item.id}"),
                ) { Text("Aprovar") }
                OutlinedButton(
                    { scope.launch { model.discard(item.id) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("discard-${item.id}"),
                ) { Text("Descartar") }
            }

            "approved" -> OutlinedButton(
                { scope.launch { model.discardApproved(item.id) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("discard-approved-${item.id}"),
            ) { Text("Descartar") }

            else -> OutlinedButton(
                { scope.launch { model.restore(item.id) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("restore-${item.id}"),
            ) { Text("Restaurar") }
        }
        if (item.status != "discarded") {
            OutlinedButton(
                { onEdit(item) },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("edit-${item.id}"),
            ) { Text("Editar") }
        }
    }
}
