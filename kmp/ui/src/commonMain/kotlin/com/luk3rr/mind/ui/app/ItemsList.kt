/*
 * Filename: ItemsList.kt
 * Created on: December 3, 2026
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import com.luk3rr.mind.core.contract.BulkAction
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.listing.ListSlice
import com.luk3rr.mind.core.study.clozePlain
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

private const val ROW_TEXT = 140

/** The filters, the search, what is selected and one page of the items. */
@Composable
internal fun ItemCatalogList(model: ItemsModel, canWrite: Boolean) {
    ItemFilters(model)
    Text(
        "${model.filtered.size} de ${model.all.size} item(ns)" +
            if (model.withoutTopic > 0) " · ${model.withoutTopic} sem tópico" else "",
        Modifier.testTag("items-count"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ListSearch(model.position, model.filtered.size, "Buscar nos itens", "items-search")
    if (canWrite && model.selected.isNotEmpty()) SelectionBar(model)
    model.notice?.let { Notice(it, MaterialTheme.colorScheme.primary, Modifier.testTag("items-notice")) }
    model.fix.problem?.let { Notice(it, MaterialTheme.colorScheme.error) }
    val slice = model.slice()
    if (model.filtered.isEmpty()) Text("Nenhum item com esses filtros.", Modifier.testTag("items-empty"))
    if (canWrite && slice.items.isNotEmpty()) SelectButtons(model, slice)
    slice.items.forEach { CatalogItem(it, model, canWrite) }
    Pager(model.position, slice)
}

@Composable
private fun SelectButtons(model: ItemsModel, slice: ListSlice<ItemInfo>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Action("Selecionar a página", "items-select-page") { model.toggleAll(slice.items.map { it.id }) }
        if (slice.pageCount > 1) {
            Action("Selecionar os ${slice.matched.size} itens da busca", "items-select-matched") {
                model.toggleAll(slice.matched.map { it.id })
            }
        }
    }
}

/** What can be done with the selected items. */
@Composable
private fun SelectionBar(model: ItemsModel) {
    val scope = rememberCoroutineScope()
    var topicDialog by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    fun apply(action: BulkAction) {
        scope.launch { model.bulk(action) }
    }
    Text("${model.selected.size} selecionado(s)", Modifier.testTag("items-selected"))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Action("Atribuir tópico…", "items-topic") { topicDialog = true }
        Action("Remover tópico", "items-no-topic") { apply(BulkAction.TOPIC) }
        Action("Aprovar", "items-approve") { apply(BulkAction.APPROVE) }
        Action("Restaurar", "items-restore") { apply(BulkAction.RESTORE) }
        Action("Descartar", "items-discard") { confirming = true }
        Action("Limpar seleção", "items-clear", model::clearSelection)
    }
    if (topicDialog) TopicDialog({ model.bulk(BulkAction.TOPIC, it) }) { topicDialog = false }
    if (confirming) DiscardSelectedDialog({ apply(BulkAction.DISCARD) }) { confirming = false }
}

@Composable
private fun DiscardSelectedDialog(onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Descartar os itens selecionados?") },
        text = { Text("Eles saem do estudo e da prática. O histórico fica guardado e dá para restaurar depois.") },
        confirmButton = {
            Button(
                {
                    onConfirm()
                    onClose()
                },
                Modifier.testTag("items-discard-confirm"),
            ) { Text("Descartar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

@Composable
private fun Action(label: String, tag: String, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text(label) }
}

@Composable
private fun CatalogItem(item: ItemInfo, model: ItemsModel, canWrite: Boolean) {
    val scope = rememberCoroutineScope()
    val text = clozePlain(item.front)
    Card(Modifier.fillMaxWidth().testTag("catalog-${item.id}")) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canWrite) {
                Checkbox(
                    item.id in model.selected,
                    { model.toggle(item.id) },
                    Modifier.testTag("catalog-select-${item.id}"),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (text.length > ROW_TEXT) text.take(ROW_TEXT) + "…" else text,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    describe(item),
                    Modifier.testTag("catalog-about-${item.id}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (canWrite && item.status != "discarded") {
                TextButton(
                    { scope.launch { model.fix.open(item.id) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("catalog-edit-${item.id}"),
                ) { Text("Editar") }
            }
        }
    }
}

/** The kind, the status, the topic, the material, where the item came from and its source, in one line. */
private fun describe(item: ItemInfo): String {
    val kind = if (item.kind ==
        "question"
    ) {
        "Questão"
    } else {
        subtypeLabel(item.subtype).replaceFirstChar { it.uppercase() }
    }
    val source = item.sourceTitle.ifEmpty { null }?.let { title ->
        item.sourcePage?.let { "$title, p. $it" } ?: title
    }
    return listOfNotNull(
        kind,
        statusLabel(item.status),
        item.topic ?: "Sem tópico",
        item.material,
        originLabel(item.origin),
        source?.let { "fonte: $it" } ?: "sem fonte",
    ).joinToString(" · ")
}
