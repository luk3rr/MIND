/*
 * Filename: TrechosScreen.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.ChunkInfo
import com.luk3rr.mind.core.contract.ChunkRole
import com.luk3rr.mind.core.contract.SearchHit
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What a chunk is, as the person reads it. */
internal fun roleLabel(role: ChunkRole?) = when (role) {
    ChunkRole.CONCEPT -> "Conceito"
    ChunkRole.EXAMPLE -> "Exemplo"
    ChunkRole.EXAM_QUESTION -> "Questão de prova"
    ChunkRole.MOTIVATING_TEXT -> "Texto motivador"
    ChunkRole.COMMENTARY -> "Comentário"
    ChunkRole.OTHER -> "Outro"
    null -> "Sem papel"
}

private fun rangeText(offset: Int, shown: Int) = if (shown > 0) " · mostrando ${offset + 1} a ${offset + shown}" else ""

/** The chunks of a material, a page at a time, with the roles to correct once the material was analyzed. */
@Composable
internal fun TrechosScreen(model: BibliotecaModel, view: LibraryView.Chunks, canWrite: Boolean) {
    val scope = rememberCoroutineScope()
    val page = model.page ?: return
    val analyzed = view.material.analysis.state == AnalysisState.DONE
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(model::back, Modifier.testTag("library-back")) { Text("‹ Biblioteca") }
        Text(
            view.material.title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
        if (!analyzed) {
            Text(
                "Este material ainda não foi analisado: os papéis dos trechos só podem ser corrigidos " +
                    "depois da análise.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("not-analyzed"),
            )
        }
        RoleFilter(view.role) { scope.launch { model.filterRole(it) } }
        Text(
            "${page.total} trechos" + rangeText(page.offset, page.chunks.size),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("chunk-range"),
        )
        page.chunks.forEach { ChunkCard(it, model, analyzed && canWrite, scope) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                { scope.launch { model.goTo(checkNotNull(page.previousOffset)) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("chunks-previous"),
                enabled = page.previousOffset != null,
            ) { Text("Anteriores") }
            OutlinedButton(
                { scope.launch { model.goTo(checkNotNull(page.nextOffset)) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("chunks-next"),
                enabled = page.nextOffset != null,
            ) { Text("Próximos") }
        }
    }
}

@Composable
private fun RoleFilter(current: String?, onPick: (String?) -> Unit) {
    val options = listOf<Pair<String?, String>>(null to "Todos") +
        ChunkRole.entries.map { it.wire to roleLabel(it) } + ("none" to "Sem papel")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (key, label) ->
            FilterChip(
                selected = current == key,
                onClick = { onPick(key) },
                label = { Text(label) },
                modifier = Modifier.heightIn(min = TOUCH_TARGET).testTag("role-filter-${key ?: "all"}"),
            )
        }
    }
}

@Composable
private fun ChunkCard(chunk: ChunkInfo, model: BibliotecaModel, editable: Boolean, scope: CoroutineScope) {
    var problem: String? by remember(chunk.id) { mutableStateOf(null) }
    var menu by remember(chunk.id) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().testTag("chunk-${chunk.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val where = listOfNotNull(chunk.page?.let { "página $it" }, chunk.section).joinToString(" · ")
            Text(
                "Trecho ${chunk.ordinal}" + if (where.isNotEmpty()) " · $where" else "",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(chunk.text)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    OutlinedButton(
                        { menu = true },
                        Modifier.heightIn(min = TOUCH_TARGET).testTag("role-${chunk.id}"),
                        enabled = editable,
                    ) { Text("Papel: ${roleLabel(chunk.role)}") }
                    DropdownMenu(menu, { menu = false }) {
                        ChunkRole.entries.forEach { role ->
                            DropdownMenuItem(
                                { Text(roleLabel(role)) },
                                {
                                    menu = false
                                    scope.launch { problem = model.label(chunk.id, role, null) }
                                },
                                Modifier.testTag("role-${chunk.id}-${role.wire}"),
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        chunk.startsUnit == true,
                        { scope.launch { problem = model.label(chunk.id, null, it) } },
                        Modifier.testTag("unit-${chunk.id}"),
                        enabled = editable,
                    )
                    Text("Abre a unidade ${chunk.unit ?: ""}".trim())
                }
            }
            problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** The chunks the search found, best first; picking one opens it in its material. */
@Composable
internal fun ResultsScreen(model: BibliotecaModel, view: LibraryView.Results) {
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(model::back, Modifier.testTag("library-back")) { Text("‹ Biblioteca") }
        Text(
            "Resultados para \"${view.query}\"",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        SearchBox(model, scope)
        SearchSummary(model, view, scope)
        if (model.hits.isEmpty()) {
            Text("Nada encontrado.", Modifier.testTag("no-hits"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        model.hits.forEach { hit -> HitCard(hit) { scope.launch { model.openHit(hit) } } }
    }
}

/** "6 trechos em 2 materiais · só em pasta “Cálculo I”", with the way to search everywhere when it was narrowed. */
@Composable
private fun SearchSummary(model: BibliotecaModel, view: LibraryView.Results, scope: CoroutineScope) {
    if (model.hits.isEmpty() && view.within.isEmpty()) return
    val found = "${chunksText(model.hits.size)} em ${model.hits.map { it.materialId }.toSet().size} materiais"
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            found + if (view.within.isEmpty()) "" else " · só em ${view.within}",
            Modifier.testTag("search-summary"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (view.within.isNotEmpty()) {
            TextButton({ scope.launch { model.searchEverywhere() } }, Modifier.testTag("search-everywhere")) {
                Text("Limpar filtro")
            }
        }
    }
}

@Composable
private fun HitCard(hit: SearchHit, onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth().testTag("hit-${hit.chunkId}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val where = listOfNotNull(hit.page?.let { "página $it" }, hit.section).joinToString(" · ")
            Text(
                hit.materialTitle + if (where.isNotEmpty()) " · $where" else "",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(hit.text)
            Button(onOpen, Modifier.heightIn(min = TOUCH_TARGET).testTag("open-hit-${hit.chunkId}")) {
                Text("Ver no material")
            }
        }
    }
}
