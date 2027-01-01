/*
 * Filename: ReaderToolbar.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val PAGE_FIELD = 64.dp
private val SEARCH_FIELD = 220.dp
private const val PERCENT = 100

/** What the toolbar needs besides the document: whether the panel is open and the field Ctrl F goes to. */
internal class ToolbarState(
    val panelOpen: Boolean,
    val shown: ShownZoom,
    val search: FocusRequester,
    val keyboardHints: Boolean,
    /** The reader itself: the keys of the shortcuts work there, so a search sends the focus back to it. */
    val reader: FocusRequester = FocusRequester(),
)

/** The controls of the reader, in groups: the panel, the page, the zoom, the way of reading and the search. */
@Composable
internal fun ReaderToolbar(model: ReaderModel, state: ToolbarState, scope: CoroutineScope) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Group {
            ToolbarAction(if (state.panelOpen) "Ocultar painel" else "Painel", "reader-panel") {
                model.side.shown = !state.panelOpen
            }
        }
        Group {
            ToolbarAction("‹", "reader-prev", model.page > 1) { model.goTo(model.page - 1) }
            PageField(model)
            Text("de ${model.total}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            ToolbarAction("›", "reader-next", model.page < model.total) { model.goTo(model.page + 1) }
        }
        Group { if (model.flowing) Letters(model) else Zoom(model, state.shown) }
        Group { Reading(model) }
        if (model.ink.allowed) Group { Writing(model, state.keyboardHints) }
        Group { Search(model, state, scope) }
    }
}

/** Controls that belong together, kept close and never broken apart. */
@Composable
internal fun Group(content: @Composable () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun Zoom(model: ReaderModel, shown: ShownZoom) {
    ToolbarAction("−", "reader-zoom-out", shown.value > model.zoomBounds.min) {
        model.zoomBy(false, shown.value)
    }
    Text("${(shown.value * PERCENT).toInt()}%", Modifier.testTag("reader-zoom"))
    ToolbarAction("+", "reader-zoom-in", shown.value < model.zoomBounds.max) {
        model.zoomBy(true, shown.value)
    }
    ToolbarAction("Ajustar à largura", "reader-fit", model.zoom != null, model::fit)
}

/** The size of the letter and the colors of the pages of a flowing book, opened by "Aa". */
@Composable
internal fun Letters(model: ReaderModel) {
    var open by remember { mutableStateOf(false) }
    val letters = model.letters
    ToolbarAction("Aa", "reader-letters") { open = !open }
    if (!open) return
    ToolbarAction("A−", "reader-letter-smaller", letters.letter > LETTER_SIZES.first) {
        letters.resize(letters.letter - LETTER_STEP)
    }
    Text("${letters.letter}", Modifier.testTag("reader-letter"))
    ToolbarAction("A+", "reader-letter-larger", letters.letter < LETTER_SIZES.last) {
        letters.resize(letters.letter + LETTER_STEP)
    }
    Chooser(
        "reader-page-theme",
        "Página",
        letters.theme.label,
        BookTheme.entries.map { theme -> Choice(theme.label) { letters.paint(theme) } },
    )
}

/** Starts and ends the writing; filled while it is on, so the mode is always in sight. */
@Composable
private fun Writing(model: ReaderModel, keyboardHints: Boolean) {
    val hint = if (keyboardHints) " (A)" else ""
    val modifier = Modifier.testTag("reader-write")
    if (model.ink.writing) {
        Button({ model.ink.write(false) }, modifier) { Text("Escrevendo$hint") }
    } else {
        OutlinedButton({ model.ink.write(true) }, modifier) { Text("Escrever$hint") }
    }
}

@Composable
private fun Reading(model: ReaderModel) {
    fun read(continuous: Boolean) {
        if (model.continuous != continuous) model.readContinuously(continuous)
    }
    Chooser(
        "reader-mode",
        "Rolagem",
        if (model.continuous) "contínua" else "por página",
        listOf(Choice("por página") { read(false) }, Choice("contínua") { read(true) }),
    )
}

@Composable
internal fun Search(model: ReaderModel, state: ToolbarState, scope: CoroutineScope) {
    OutlinedTextField(
        model.query,
        model::type,
        Modifier.width(SEARCH_FIELD).focusRequester(state.search).onFocusChanged { model.typing = it.isFocused }
            .onPreviewKeyEvent { leaveOrSkip(it, model, state.reader) }.testTag("reader-query"),
        placeholder = {
            Text("Buscar no ${if (model.flowing) "livro" else "PDF"}" + if (state.keyboardHints) " (Ctrl+F)" else "")
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                scope.launch { model.search() }
                state.reader.requestFocus()
            },
        ),
    )
    ToolbarAction("Buscar", "reader-search", model.query.isNotBlank()) { scope.launch { model.search() } }
    SearchResult(model)
}

/** Esc leaves the search and goes back to the reader; the `/` that took the person here is not written into it. */
private fun leaveOrSkip(event: KeyEvent, model: ReaderModel, reader: FocusRequester): Boolean {
    if (event.type == KeyEventType.KeyUp) {
        model.slashPending = false
        return false
    }
    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
        model.slashPending = false
        reader.requestFocus()
        return true
    }
    val typedSlash = event.type != KeyEventType.KeyDown && event.utf16CodePoint == '/'.code
    if (model.slashPending && typedSlash) {
        model.slashPending = false
        return true
    }
    return false
}

@Composable
internal fun PageField(model: ReaderModel) {
    // What is being typed, until the person goes there; otherwise the field follows the page.
    var typed: String? by remember(model.page) { mutableStateOf(null) }
    OutlinedTextField(
        typed ?: model.page.toString(),
        { typed = it.filter(Char::isDigit) },
        Modifier.width(PAGE_FIELD).onFocusChanged { model.typing = it.isFocused }.testTag("reader-page-field"),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(
            onGo = {
                typed?.toIntOrNull()?.let(model::goTo)
                typed = null
            },
        ),
    )
}

@Composable
private fun SearchResult(model: ReaderModel) {
    val found = model.found ?: return
    if (found.hits.isEmpty()) {
        Text("Nenhuma ocorrência", Modifier.testTag("reader-hits"))
        return
    }
    Text(
        "${model.hitIndex + 1} de ${found.hits.size} ocorrências" +
            if (found.truncated) " · mostrando as primeiras" else "",
        Modifier.testTag("reader-hits"),
    )
    ToolbarAction("‹ Anterior", "reader-hit-prev") { model.moveHit(-1) }
    ToolbarAction("Próximo ›", "reader-hit-next") { model.moveHit(1) }
}

@Composable
internal fun ToolbarAction(label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.testTag(tag), enabled = enabled) { Text(label) }
}
