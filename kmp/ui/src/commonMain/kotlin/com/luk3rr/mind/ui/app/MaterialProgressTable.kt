/*
 * Filename: MaterialProgressTable.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.MaterialStat
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.Meter
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private val TITLE_WIDTH = 170.dp
private val COUNT_WIDTH = 68.dp
private val ACCURACY_WIDTH = 96.dp
private val ACTIONS_WIDTH = 112.dp
private const val GOOD_ACCURACY = 0.8
private const val FAIR_ACCURACY = 0.6

/** What can be done from the row of a material. */
class MaterialActions(val study: (MaterialStat) -> Unit, val pretest: (MaterialStat) -> Unit)

/** What was made from each material and how the study of it is going, searched by title and in pages. */
@Composable
internal fun MaterialProgress(all: List<MaterialStat>, position: ListPosition, actions: MaterialActions) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Text("Progresso por material", style = MaterialTheme.typography.titleMedium)
            Text(
                if (all.isEmpty()) {
                    "Nenhum material ainda."
                } else {
                    "O que foi criado de cada material e como o estudo está indo. " +
                        "O sugerido é o que mais pede atenção agora."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ListSearch(position, all.size, "Filtrar materiais", "progress-search")
            val slice = position.slice(all) { it.title }
            if (slice.items.isNotEmpty()) {
                DataTable(columns(actions), slice.items, { it.materialId }, rowTag = { "progress-${it.materialId}" })
            }
            Pager(position, slice)
        }
    }
}

private fun count(title: String, primary: Boolean = false, of: (MaterialStat) -> Int) =
    TableColumn<MaterialStat>(title, COUNT_WIDTH, numeric = true, primary = primary) { Text(of(it).toString()) }

private fun columns(actions: MaterialActions) = listOf(
    TableColumn<MaterialStat>("Material", TITLE_WIDTH, grow = 1f, primary = true) { Title(it) },
    count("Itens") { it.created },
    count("A revisar") { it.toReview },
    count("Aprovados") { it.approved },
    count("Estudados") { it.studied },
    count("Novos") { it.unseen },
    count("Vencidos", primary = true) { it.due },
    TableColumn("Acerto", ACCURACY_WIDTH, numeric = true, primary = true) { Accuracy(it) },
    TableColumn("", ACTIONS_WIDTH, primary = true) { Buttons(it, actions) },
)

@Composable
private fun Title(material: MaterialStat) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(material.title)
            if (material.suggested) Pill("sugerido", MaterialTheme.colorScheme.primary)
        }
        focusLabel(material.focus)?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Accuracy(material: MaterialStat) {
    val palette = LocalPalette.current
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(percent(material.accuracy))
        material.accuracy?.let { rate ->
            val color = when {
                rate >= GOOD_ACCURACY -> palette.success
                rate >= FAIR_ACCURACY -> palette.warning
                else -> palette.danger
            }
            Meter(rate, color)
        }
        if (material.smallSample && material.events > 0) {
            Text(
                "poucos dados",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Buttons(material: MaterialStat, actions: MaterialActions) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        if (material.approved > 0) {
            OutlinedButton({ actions.study(material) }, Modifier.testTag("study-material-${material.materialId}")) {
                Text("Estudar")
            }
        }
        if (material.questions > 0) {
            OutlinedButton({ actions.pretest(material) }, Modifier.testTag("pretest-${material.materialId}")) {
                Text("Pré-teste")
            }
        }
    }
}
