/*
 * Filename: ReaderOutlinePanel.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.luk3rr.mind.ui.controls.FoldButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.PanelRow
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.flow.first

/** The tab of the table of contents: the search, the folding of its sections and the entries. */
@Composable
internal fun ReaderOutlinePanel(model: ReaderModel, go: (Int) -> Unit) {
    val entries = model.outline
    if (entries.isEmpty()) {
        Text(
            "Este PDF não tem índice.",
            Modifier.padding(Space.s).testTag("reader-no-outline"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val side = model.side
    val parents = remember(entries) { outlineParents(entries) }
    val branches = remember(parents) { outlineBranches(parents) }
    val rows = remember(entries, side.folded, side.query) { outlineRows(entries, parents, side.folded, side.query) }
    val searching = side.query.isNotBlank()
    // The entry being read: the last one that starts at or before the page on screen.
    val current = entries.indexOfLast { it.page <= model.page }
    val marked = shownEntry(rows, parents, current)
    val list = rememberLazyListState()
    FollowReading(list, current, searching) { rows.indexOfFirst { it.index == marked } }
    LaunchedEffect(side.query) { if (searching) list.scrollToItem(0) }
    Column(Modifier.fillMaxSize().padding(top = Space.s)) {
        Search(model)
        if (branches.isNotEmpty() && !searching) Folding(side, branches)
        if (rows.isEmpty()) {
            Text(
                "Nenhum resultado.",
                Modifier.padding(Space.s).testTag("reader-outline-none"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.fillMaxSize().testTag("reader-outline"), state = list) {
            items(rows, key = { it.index }) { row ->
                PanelRow(
                    row.entry.title,
                    row.index == marked,
                    "reader-outline-${row.index}",
                    { go(row.entry.page) },
                    level = row.entry.level,
                    end = row.entry.page.toString(),
                    found = row.matches,
                    // Titles line up whether they fold or not; a flat list has no room to give away.
                    lead = if (branches.isEmpty()) null else ({ Fold(side, row, searching) }),
                )
            }
        }
    }
}

/** Brings the entry being read into view when it changes, unless it is there already. */
@Composable
private fun FollowReading(list: LazyListState, current: Int, searching: Boolean, position: () -> Int) {
    LaunchedEffect(current, searching) {
        if (searching) return@LaunchedEffect
        val visible = snapshotFlow { list.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
        val at = position()
        // Two entries above it stay in view, to say where it is.
        if (at >= 0 && visible.none { it.index == at }) list.scrollToItem((at - 2).coerceAtLeast(0))
    }
}

@Composable
private fun Fold(side: ReaderSide, row: OutlineRow, searching: Boolean) {
    // A search opens the way to what it finds: there is nothing to fold until it is cleared.
    if (!row.hasChildren || searching) {
        Spacer(Modifier.size(TOUCH_TARGET))
        return
    }
    FoldButton(
        row.open,
        row.entry.title,
        { side.folded = if (row.open) side.folded + row.index else side.folded - row.index },
        Modifier.testTag("reader-fold-${row.index}"),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Folding(side: ReaderSide, branches: Set<Int>) {
    FlowRow(Modifier.fillMaxWidth()) {
        TextButton(
            { side.folded = branches },
            Modifier.testTag("reader-outline-fold-all"),
            enabled = !side.folded.containsAll(branches),
        ) { Text("Recolher tudo", style = MaterialTheme.typography.bodySmall) }
        TextButton(
            { side.folded = emptySet() },
            Modifier.testTag("reader-outline-open-all"),
            enabled = side.folded.isNotEmpty(),
        ) { Text("Expandir tudo", style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun Search(model: ReaderModel) {
    val side = model.side
    var focused by remember { mutableStateOf(false) }
    // The keys of the reader stay out of what is typed here, and come back if the panel closes under the cursor.
    DisposableEffect(model) { onDispose { if (focused) model.typing = false } }
    OutlinedTextField(
        side.query,
        { side.query = it },
        Modifier.fillMaxWidth().padding(bottom = Space.xs).testTag("reader-outline-query")
            .onFocusChanged {
                if (it.isFocused != focused) model.typing = it.isFocused
                focused = it.isFocused
            }
            // Esc clears the search; with nothing to clear it leaves the field, as in any other.
            .onPreviewKeyEvent { event ->
                val clear = event.key == Key.Escape && side.query.isNotEmpty()
                if (clear && event.type == KeyEventType.KeyDown) side.query = ""
                clear
            },
        placeholder = { Text("Buscar no índice") },
        trailingIcon = if (side.query.isEmpty()) {
            null
        } else {
            {
                TextButton(
                    { side.query = "" },
                    Modifier.testTag("reader-outline-clear").semantics { contentDescription = "Limpar a busca" },
                ) { Text("×") }
            }
        },
        singleLine = true,
    )
}
