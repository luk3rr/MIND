/*
 * Filename: LibraryFilterBar.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.contract.FolderChoice
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space

/**
 * The tags to narrow a list by, those in the filter first and marked, and "Limpar filtro" while something narrows it.
 * Nothing is drawn while no material has a tag and the filter is empty.
 */
@Composable
internal fun TagFilter(narrowing: MaterialFilterState, onToggle: (String) -> Unit, onClear: () -> Unit) {
    if (narrowing.tags.isEmpty() && !narrowing.filter.active) return
    FlowRow(
        Modifier.fillMaxWidth().testTag("tag-filter"),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (narrowing.tags.isNotEmpty()) {
            Text("Tags:", color = MaterialTheme.colorScheme.onSurfaceVariant)
            narrowing.tags.forEachIndexed { index, tag ->
                val on = narrowing.filter.tags.any { it.equals(tag, ignoreCase = true) }
                val tagged = Modifier.testTag("filter-tag-$index")
                if (on) {
                    Button({ onToggle(tag) }, tagged) { Text("#$tag ×") }
                } else {
                    OutlinedButton({ onToggle(tag) }, tagged) { Text("#$tag") }
                }
            }
        }
        if (narrowing.filter.active) TextButton(onClear, Modifier.testTag("filter-clear")) { Text("Limpar filtro") }
    }
}

/** The strip above a list of materials to generate from: a folder to choose and the tags, as in the library. */
@Composable
internal fun FilterStrip(
    narrowing: MaterialFilterState,
    onFolder: (FolderChoice?) -> Unit,
    onTag: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (narrowing.folders.isEmpty() && narrowing.tags.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        if (narrowing.folders.isNotEmpty()) {
            val choices = listOf(
                Choice("Todos os materiais") { onFolder(null) },
                Choice(MaterialFilterState.NO_FOLDER) { onFolder(FolderChoice(none = true)) },
            ) + narrowing.folders.map { folder -> Choice(folder.name) { onFolder(FolderChoice(folder.id)) } }
            Chooser("generate-folder", "Pasta", narrowing.folderName ?: "Todos os materiais", choices)
        }
        TagFilter(narrowing, onTag, onClear)
    }
}

/** What narrows the list and how many materials are left; empty while nothing does. */
@Composable
internal fun FilterSummary(narrowing: MaterialFilterState, shown: Int) {
    narrowing.summary(shown)?.let {
        Text(it, Modifier.testTag("filter-summary"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The bar above the table while materials are marked: how many, and what can be done to all of them. */
@Composable
internal fun SelectionBar(count: Int, ask: (FolderAction) -> Unit, ids: List<Int>, onClear: () -> Unit) {
    if (count == 0) return
    Card(Modifier.fillMaxWidth().testTag("selection-bar")) {
        Row(
            Modifier.padding(Space.s),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${materialsText(count)} ${if (count == 1) "marcado" else "marcados"}",
                Modifier.testTag("selection-count"),
            )
            OutlinedButton({ ask(FolderAction.Move(ids)) }, Modifier.testTag("selection-move")) { Text("Mover para…") }
            OutlinedButton({ ask(FolderAction.Tags(ids)) }, Modifier.testTag("selection-tags")) { Text("Tags…") }
            TextButton(onClear, Modifier.testTag("selection-clear")) { Text("Limpar seleção") }
        }
    }
}
