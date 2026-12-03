/*
 * Filename: PraticarFilters.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.StudyFilter
import com.luk3rr.mind.core.listing.sliceOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

private val TOUCH_TARGET = 48.dp

/** One choice of a menu: what it says, and what happens when it is picked. */
internal class Choice(val label: String, val pick: () -> Unit)

/** From this many choices on, the menu has a field to find one by typing. */
private const val SEARCHABLE_FROM = 9

/** A button that shows the current choice and opens a menu with all of them. */
@Composable
internal fun Chooser(tag: String, title: String, current: String, choices: List<Choice>) {
    var open by remember { mutableStateOf(false) }
    var query by remember(open) { mutableStateOf("") }
    Box {
        OutlinedButton({ open = true }, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text("$title: $current") }
        DropdownMenu(open, { open = false }) {
            if (choices.size >= SEARCHABLE_FROM) {
                OutlinedTextField(
                    query,
                    { query = it },
                    Modifier.padding(horizontal = 12.dp).testTag("$tag-search"),
                    label = { Text("Filtrar") },
                    singleLine = true,
                )
            }
            val found = sliceOf(choices.indices.toList(), query, 1, choices.size) { choices[it].label }.items
            found.forEach { index ->
                val choice = choices[index]
                DropdownMenuItem(
                    { Text(choice.label) },
                    {
                        open = false
                        choice.pick()
                    },
                    Modifier.testTag("$tag-$index"),
                )
            }
        }
    }
}

private fun List<Facet>.labelOf(selected: (Facet) -> Boolean): String =
    firstOrNull(selected)?.let { "${it.label} (${it.count})" } ?: "Todos"

private fun List<Facet>.choices(all: () -> Unit, pick: (Facet) -> Unit): List<Choice> =
    listOf(Choice("Todos", all)) + map { facet -> Choice("${facet.label} (${facet.count})") { pick(facet) } }

private fun Facet.number(): Int? = (key as? JsonPrimitive)?.intOrNull

private fun Facet.text(): String? = (key as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

/** What the questions are restricted to, and how the groups of the queue alternate. */
@Composable
internal fun FilterRow(model: PraticarModel, scope: CoroutineScope) {
    val facets = model.facets ?: return
    val filter = model.filter
    fun change(next: StudyFilter) {
        scope.launch { model.setFilter(next) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val topics = facets.topics.filter { it.number() != null }
        Chooser(
            "filter-topic",
            "Tópico",
            topics.labelOf { it.number() == filter.topicId },
            topics.choices({ change(filter.copy(topicId = null)) }) { change(filter.copy(topicId = it.number())) },
        )
        val materials = facets.materials.filter { it.number() != null }
        Chooser(
            "filter-material",
            "Material",
            materials.labelOf { it.number() == filter.materialId },
            materials.choices({
                change(filter.copy(materialId = null))
            }) { change(filter.copy(materialId = it.number())) },
        )
        val types = facets.subtypes.filter { it.text() != null }
        Chooser(
            "filter-type",
            "Tipo",
            types.labelOf { it.text() == filter.subtype },
            types.choices({ change(filter.copy(subtype = null)) }) { change(filter.copy(subtype = it.text())) },
        )
        Chooser(
            "mix",
            "Misturar",
            mixLabel(model.mixChoice),
            MixChoice.entries.map { choice ->
                Choice(mixLabel(choice)) { scope.launch { model.setMix(choice) } }
            },
        )
    }
}

private fun mixLabel(choice: MixChoice) = when (choice) {
    MixChoice.SETTING -> "como nos ajustes"
    MixChoice.NONE -> "não misturar"
    MixChoice.TOPIC -> "por tópico"
    MixChoice.MATERIAL -> "por material"
}
