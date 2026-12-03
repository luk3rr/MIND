/*
 * Filename: ItemsFilters.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.listing.ItemFilter
import com.luk3rr.mind.core.listing.StatusChoice
import com.luk3rr.mind.core.listing.WITHOUT_TOPIC
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton

private val KINDS = listOf("card" to "Cards", "question" to "Questões")
private val ORIGINS = listOf(
    "generated" to "Gerado",
    "manual" to "Manual",
    "reader" to "Do leitor",
    "import" to "Importado",
    "error_note" to "Caderno de erros",
)

internal fun originLabel(origin: String) = ORIGINS.firstOrNull { it.first == origin }?.second ?: origin

private fun statusChoiceLabel(choice: StatusChoice) = when (choice) {
    StatusChoice.IN_USE -> "em uso"
    StatusChoice.DRAFT -> "rascunhos"
    StatusChoice.APPROVED -> "aprovados"
    StatusChoice.DISCARDED -> "descartados"
    StatusChoice.ALL -> "todos"
}

/** A menu with "Todos" and one choice for each value, which changes one field of the filter. */
@Composable
private fun <T> FieldChooser(
    tag: String,
    title: String,
    current: T?,
    values: List<Pair<T, String>>,
    pick: (T?) -> Unit,
) {
    Chooser(
        tag,
        title,
        values.firstOrNull { it.first == current }?.second ?: "Todos",
        listOf(Choice("Todos") { pick(null) }) + values.map { (value, label) -> Choice(label) { pick(value) } },
    )
}

/** What the list of items is restricted to. */
@Composable
internal fun ItemFilters(model: ItemsModel) {
    val filter = model.filter
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Chooser(
            "items-status",
            "Situação",
            statusChoiceLabel(filter.status),
            StatusChoice.entries.map { Choice(statusChoiceLabel(it)) { model.change(filter.copy(status = it)) } },
        )
        FieldChooser("items-kind", "Tipo", filter.kind, KINDS) { model.change(filter.copy(kind = it)) }
        FieldChooser("items-origin", "Origem", filter.origin, ORIGINS) { model.change(filter.copy(origin = it)) }
        FieldChooser("items-material", "Material", filter.materialId, model.materials) {
            model.change(filter.copy(materialId = it))
        }
        val topics = listOf(WITHOUT_TOPIC to "Sem tópico") + model.topics.map { it.id to it.name }
        FieldChooser("items-topic-filter", "Tópico", filter.topicId, topics) { model.change(filter.copy(topicId = it)) }
        if (filter != ItemFilter()) {
            TextButton({ model.change(ItemFilter()) }, Modifier.heightIn(min = TOUCH_TARGET).testTag("items-reset")) {
                Text("Limpar filtros")
            }
        }
    }
}
