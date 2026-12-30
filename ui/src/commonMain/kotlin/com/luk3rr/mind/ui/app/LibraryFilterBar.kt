/*
 * Filename: LibraryFilterBar.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.library.ReadFilter
import com.luk3rr.mind.ui.controls.Button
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

/** What a choice of the read filter is called. */
internal val ReadFilter.label: String
    get() = when (this) {
        ReadFilter.ALL -> "Todos"
        ReadFilter.READ -> "Lidos"
        ReadFilter.UNREAD -> "Não lidos"
    }

/** Which PDFs the list shows by whether they were read; the same in Materiais and in the Acervo. */
@Composable
internal fun ReadChooser(tag: String, current: ReadFilter, onPick: (ReadFilter) -> Unit) {
    val choices = ReadFilter.entries.map { read -> Choice(read.label, read.key) { onPick(read) } }
    Chooser(tag, "Leitura", current.label, choices)
}

/** What narrows the list and how many materials are left; empty while nothing does. */
@Composable
internal fun FilterSummary(narrowing: MaterialFilterState, shown: Int) {
    narrowing.summary(shown)?.let {
        Text(it, Modifier.testTag("filter-summary"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The bar above the grid while materials are being selected: how many are marked and what can be done to them. */
@Composable
internal fun SelectionBar(count: Int, onTags: () -> Unit, onDelete: () -> Unit, onAll: () -> Unit, onDone: () -> Unit) {
    BulkBar(
        count,
        BulkBarTags("selection-bar", "selection-count", "selection-all", "selection-clear"),
        onAll,
        onDone,
        // The boxes are a mode here: the way out is there with nothing marked too.
        counted = true,
    ) {
        BulkAction("Tags…", "selection-tags", enabled = count > 0, onClick = onTags)
        BulkAction("Apagar", "selection-delete", enabled = count > 0, destructive = true, onClick = onDelete)
    }
}
