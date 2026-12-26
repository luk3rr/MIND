/*
 * Filename: ItemsList.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.material3.AlertDialog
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
import com.luk3rr.mind.core.contract.BulkAction
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.listing.ListSlice
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

/** The filters, the search, what is selected and one page of the items. */
@Composable
internal fun ItemCatalogList(model: ItemsModel, canWrite: Boolean) {
    ItemFilters(model)
    Text(
        "${model.filtered.size} de ${model.all.size} ${if (model.all.size == 1) "item" else "itens"}" +
            if (model.withoutTopic > 0) " · ${model.withoutTopic} sem tópico" else "",
        Modifier.testTag("items-count"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ListSearch(model.position, model.filtered.size, "Buscar nos itens", "items-search")
    model.notice?.let { Notice(it, MaterialTheme.colorScheme.primary, Modifier.testTag("items-notice")) }
    model.fix.problem?.let { Notice(it, MaterialTheme.colorScheme.error) }
    val slice = model.slice()
    if (model.filtered.isEmpty()) Text("Nenhum item com esses filtros.", Modifier.testTag("items-empty"))
    if (canWrite && (slice.items.isNotEmpty() || model.selected.isNotEmpty())) ItemsBulkBar(model, slice)
    if (slice.items.isNotEmpty()) ItemsTable(slice.items, model, canWrite)
    Pager(model.position, slice)
}

/** What can be done with the selected items. */
@Composable
private fun ItemsBulkBar(model: ItemsModel, slice: ListSlice<ItemInfo>) {
    val scope = rememberCoroutineScope()
    var topicDialog by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    fun apply(action: BulkAction) {
        scope.launch { model.bulk(action) }
    }
    BulkBar(
        model.selected.size,
        BulkBarTags("items-bulk", "items-selected", "items-select-matched", "items-clear"),
        onAll = { model.toggleAll(slice.matched.map { it.id }) },
        onCancel = model::clearSelection,
        onPage = { model.toggleAll(slice.items.map { it.id }) }.takeIf { slice.pageCount > 1 },
        pageTag = "items-select-page",
    ) {
        BulkAction("Atribuir tópico…", "items-topic") { topicDialog = true }
        BulkAction("Remover tópico", "items-no-topic") { apply(BulkAction.TOPIC) }
        BulkAction("Aprovar", "items-approve") { apply(BulkAction.APPROVE) }
        BulkAction("Restaurar", "items-restore") { apply(BulkAction.RESTORE) }
        BulkAction("Descartar", "items-discard", destructive = true) { confirming = true }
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
