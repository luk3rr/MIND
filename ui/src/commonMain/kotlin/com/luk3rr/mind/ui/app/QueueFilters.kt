/*
 * Filename: QueueFilters.kt
 * Created on: December 3, 2026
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
import com.luk3rr.mind.core.contract.MixBy
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.core.contract.StudyFilter
import com.luk3rr.mind.core.listing.sliceOf
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.SelectBox
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton

/** How a queue is mixed; [SETTING] follows the "alternate topics" practice of the workspace. */
enum class MixChoice { SETTING, NONE, TOPIC, MATERIAL }

/** What a queue alternates by, `null` when it is not mixed. A filtered queue is never mixed. */
internal fun mixOf(choice: MixChoice, filter: StudyFilter, interleave: Boolean): MixBy? {
    if (filter != StudyFilter()) return null
    return when (choice) {
        MixChoice.NONE -> null
        MixChoice.TOPIC -> MixBy.TOPIC
        MixChoice.MATERIAL -> MixBy.MATERIAL
        MixChoice.SETTING -> MixBy.TOPIC.takeIf { interleave }
    }
}

/** One choice of a menu: what it says, and what happens when it is picked. */
internal class Choice(val label: String, val key: String? = null, val pick: () -> Unit)

/** From this many choices on, the menu has a field to find one by typing. */
private const val SEARCHABLE_FROM = 9

/** A button that shows the current choice and opens a menu with all of them. */
@Composable
internal fun Chooser(tag: String, title: String, current: String, choices: List<Choice>, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    var query by remember(open) { mutableStateOf("") }
    Box {
        SelectBox(title, current, { open = true }, Modifier.testTag(tag), enabled)
        DropdownMenu(open, { open = false }) {
            if (choices.size >= SEARCHABLE_FROM) {
                OutlinedTextField(
                    query,
                    { query = it },
                    Modifier.padding(horizontal = 12.dp).testTag("$tag-search"),
                    placeholder = { Text("Filtrar") },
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
                    Modifier.testTag("$tag-${choice.key ?: index}"),
                )
            }
        }
    }
}

private val TYPE_NAMES =
    mapOf(
        "qa" to "Pergunta e resposta",
        "cloze" to "Lacuna",
        "compare" to "Comparação (X vs Y)",
        "true_false" to "Verdadeiro ou falso",
        "certo_errado" to "Certo ou errado",
        "multiple_choice" to "Múltipla escolha",
    )

private fun Facet.described(): String = "${text()?.let(TYPE_NAMES::get) ?: label} ($count)"

private fun List<Facet>.current(selected: (Facet) -> Boolean): String = firstOrNull(selected)?.described() ?: "Todos"

private fun List<Facet>.choices(all: () -> Unit, pick: (Facet) -> Unit): List<Choice> =
    listOf(Choice("Todos", pick = all)) + map { facet -> Choice(facet.described()) { pick(facet) } }

/** What a folded queue filter says about itself: what is chosen, or that nothing is, and the mix. */
internal fun queueSummary(facets: StudyFacets, filter: StudyFilter, mix: MixChoice): String {
    val chosen =
        listOfNotNull(
            facets.topics.firstOrNull { it.number() != null && it.number() == filter.topicId }?.described(),
            facets.materials.firstOrNull { it.number() != null && it.number() == filter.materialId }?.described(),
            facets.subtypes.firstOrNull { it.text() != null && it.text() == filter.subtype }?.described(),
        )
    return if (filter == StudyFilter()) "Todos · ${mixLabel(mix)}" else chosen.joinToString(" · ")
}

/** What a queue is restricted to (topic, material and type) and how its groups alternate. */
@Composable
internal fun QueueFilterRow(
    facets: StudyFacets,
    filter: StudyFilter,
    mix: MixChoice,
    onFilter: (StudyFilter) -> Unit,
    onMix: (MixChoice) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val topics = facets.topics.filter { it.number() != null }
        Chooser(
            "filter-topic",
            "Tópico",
            topics.current { it.number() == filter.topicId },
            topics.choices({ onFilter(filter.copy(topicId = null)) }) { onFilter(filter.copy(topicId = it.number())) },
        )
        val materials = facets.materials.filter { it.number() != null }
        Chooser(
            "filter-material",
            "Material",
            materials.current { it.number() == filter.materialId },
            materials.choices({ onFilter(filter.copy(materialId = null)) }) {
                onFilter(filter.copy(materialId = it.number()))
            },
        )
        val types = facets.subtypes.filter { it.text() != null }
        Chooser(
            "filter-type",
            "Tipo",
            types.current { it.text() == filter.subtype },
            types.choices({ onFilter(filter.copy(subtype = null)) }) { onFilter(filter.copy(subtype = it.text())) },
        )
        MixChooser(mix, filtered = filter != StudyFilter(), onMix)
        if (filter != StudyFilter()) {
            TextButton({ onFilter(StudyFilter()) }, Modifier.heightIn(min = TOUCH_TARGET).testTag("filter-clear")) {
                Text("Limpar filtros")
            }
        }
    }
}

@Composable
private fun MixChooser(mix: MixChoice, filtered: Boolean, onMix: (MixChoice) -> Unit) {
    Chooser(
        "mix",
        "Misturar",
        if (filtered) "desligado com filtro" else mixLabel(mix),
        MixChoice.entries.map { choice -> Choice(mixLabel(choice)) { onMix(choice) } },
        enabled = !filtered,
    )
}

private fun mixLabel(choice: MixChoice) = when (choice) {
    MixChoice.SETTING -> "como nos ajustes"
    MixChoice.NONE -> "não misturar"
    MixChoice.TOPIC -> "por tópico"
    MixChoice.MATERIAL -> "por material"
}
