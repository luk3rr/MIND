/*
 * Filename: ItemsTable.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.BulkAction
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.study.clozePlain
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.LocalStackedRow
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.actionColumn
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private const val ROW_TEXT = 140
private const val LINES = 3
private const val STACKED_LINES = 2
private val CHECK_WIDTH = 32.dp
private val ITEM_WIDTH = 180.dp
private val NAME_WIDTH = 96.dp
private val SHORT_WIDTH = 72.dp
private val STATUS_WIDTH = 80.dp
private val ACTIONS_WIDTH = 144.dp

/** One page of the items, one in each row. */
@Composable
internal fun ItemsTable(items: List<ItemInfo>, model: ItemsModel, canWrite: Boolean) {
    val columns = listOfNotNull(
        selection(model).takeIf { canWrite },
        TableColumn<ItemInfo>("Item", ITEM_WIDTH, grow = 2f, primary = true) { Front(it) },
        words("Tipo", NAME_WIDTH) { kindOf(it) },
        words("Tópico", NAME_WIDTH, grow = 0.5f) { it.topic ?: "Sem tópico" },
        words("Material", NAME_WIDTH, grow = 0.5f) { it.material ?: "—" },
        words("Origem", SHORT_WIDTH) { originLabel(it.origin) },
        words("Fonte", NAME_WIDTH, grow = 0.5f) { sourceOf(it) },
        TableColumn("Situação", STATUS_WIDTH, primary = true) { Status(it.status) },
        actions(model).takeIf { canWrite },
    )
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth()) {
        DataTable(
            columns,
            items,
            { it.id },
            Modifier.padding(vertical = Space.xs),
            rowTag = { "catalog-${it.id}" },
            // A press on the row edits; a discarded item is not edited, so its row only opens.
            onRow = { item ->
                {
                    scope.launch { model.fix.open(item.id) }
                    Unit
                }.takeIf { canWrite && item.status != "discarded" }
            },
        )
    }
}

private fun selection(model: ItemsModel) =
    TableColumn<ItemInfo>("", CHECK_WIDTH, primary = true, leading = true) { item ->
        Checkbox(item.id in model.selected, { model.toggle(item.id) }, Modifier.testTag("catalog-select-${item.id}"))
    }

private fun actions(model: ItemsModel) = actionColumn<ItemInfo>(ACTIONS_WIDTH) { item ->
    val scope = rememberCoroutineScope()
    val discarded = item.status == "discarded"
    // A stacked row has no room for two buttons: "Editar" goes into "Mais", and a press on the row edits too.
    val stacked = LocalStackedRow.current
    var discarding by remember(item.id) { mutableStateOf(false) }
    if (discarding) {
        DiscardDialog(discardName(item.kind), many = false, {
            scope.launch { model.one(item.id, BulkAction.DISCARD) }
        }) { discarding = false }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!discarded && !stacked) {
            TextButton({ scope.launch { model.fix.open(item.id) } }, Modifier.testTag("catalog-edit-${item.id}")) {
                Text("Editar")
            }
        }
        val action = if (discarded) {
            MenuAction("Restaurar", "catalog-restore-${item.id}", run = {
                scope.launch { model.one(item.id, BulkAction.RESTORE) }
            })
        } else {
            MenuAction("Descartar", "catalog-discard-${item.id}", destructive = true, run = { discarding = true })
        }
        val edit = MenuAction("Editar", "catalog-edit-${item.id}", run = {
            scope.launch { model.fix.open(item.id) }
        })
        ActionMenu(listOfNotNull(edit.takeIf { stacked && !discarded }, action), "catalog-more-${item.id}")
    }
}

private fun words(title: String, width: Dp, grow: Float = 0f, of: (ItemInfo) -> String) =
    TableColumn<ItemInfo>(title, width, grow) {
        Text(
            of(it),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }

@Composable
private fun Front(item: ItemInfo) {
    val text = clozePlain(item.front)
    Text(
        if (text.length > ROW_TEXT) text.take(ROW_TEXT) + "…" else text,
        maxLines = if (LocalStackedRow.current) STACKED_LINES else LINES,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Status(status: String) {
    val palette = LocalPalette.current
    val color = when (status) {
        "approved" -> palette.success
        "discarded" -> palette.muted
        else -> palette.warning
    }
    Pill(statusLabel(status), color)
}

private fun kindOf(item: ItemInfo) =
    if (item.kind == "question") "Questão" else subtypeLabel(item.subtype).replaceFirstChar { it.uppercase() }

/** Where the item points to; the name of the source is left out when it is the material of the row. */
private fun sourceOf(item: ItemInfo): String {
    val title = item.sourceTitle.ifEmpty { null } ?: return "sem fonte"
    val page = item.sourcePage?.let { "p. $it" }
    return listOfNotNull(title.takeIf { it != item.material || page == null }, page).joinToString(", ")
}
