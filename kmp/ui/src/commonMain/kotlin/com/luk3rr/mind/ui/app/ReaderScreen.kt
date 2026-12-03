/*
 * Filename: ReaderScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TOUCH_TARGET = 48.dp
private val PAGE_FIELD = 96.dp

/** How long a page stays on screen before it is remembered as where the person is. */
private const val SAVE_AFTER_MS = 800L

/** The zoom on screen, which the reader of pages reports so the buttons step from it. */
internal class ShownZoom {
    var value by mutableStateOf(1f)
}

/** Reads the original PDF of a material inside the app: pages, zoom, search and the cited passage. */
@Composable
fun ReaderScreen(
    model: ReaderModel,
    novo: NovoItemModel,
    canWrite: Boolean,
    keyboardHints: Boolean,
    modifier: Modifier = Modifier,
    /** Leaves the reader; `null` in a window of its own. */
    onBack: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val keys = remember { FocusRequester() }
    val search = remember { FocusRequester() }
    val shown = remember { ShownZoom() }
    LaunchedEffect(model) { model.load() }
    LaunchedEffect(model, model.page, model.total) {
        if (model.total > 0) {
            model.interact()
            delay(SAVE_AFTER_MS)
            if (canWrite) model.savePosition()
        }
    }
    LaunchedEffect(model.info) { if (model.info != null) keys.requestFocus() }
    Column(
        modifier.fillMaxSize().focusRequester(keys).onKeyEvent { onShortcut(it, model, shown.value, search) }
            .focusable().testTag("reader"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Header(model, scope, onBack)
        val info = model.info
        when {
            model.failure != null -> Notice(checkNotNull(model.failure), MaterialTheme.colorScheme.error)

            info == null -> Text("Abrindo o PDF…")

            else -> {
                Toolbar(model, shown, search, scope)
                model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
                SelectionPanel(model, novo, canWrite)
                novo.created?.let { Text(it, Modifier.testTag("reader-created")) }
                ReaderPages(model, info, shown, Modifier.weight(1f).fillMaxWidth())
                Text(
                    "Página ${model.page} de ${model.total}" +
                        if (keyboardHints) " · ← → mudam de página, Ctrl + e − o zoom, Ctrl F busca" else "",
                    Modifier.testTag("reader-position"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    val generation = model.generation
    if (novo.open) {
        NovoItemDialog(novo)
    } else if (generation != null) {
        SelectionGenerationDialog(
            generation,
            scope,
            onEdit = { row ->
                scope.launch {
                    novo.startFromDraft(row.suggestion, generation.materialId, generation.page) { input, created ->
                        generation.saved(row.id, input, created)
                    }
                }
            },
            onClose = model::closeGeneration,
        )
    }
}

private fun onShortcut(event: KeyEvent, model: ReaderModel, zoom: Float, search: FocusRequester): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val action: (() -> Unit)? = if (event.isCtrlPressed) {
        zoomShortcut(event.key, model, zoom) ?: focusSearch(search).takeIf { event.key == Key.F }
    } else {
        pageShortcut(event.key, model)
    }
    action?.invoke()
    return action != null
}

private fun focusSearch(search: FocusRequester): () -> Unit = { search.requestFocus() }

private fun zoomShortcut(key: Key, model: ReaderModel, zoom: Float): (() -> Unit)? = when (key) {
    Key.Equals, Key.Plus, Key.NumPadAdd -> { -> model.zoomBy(ZOOM_STEP, zoom) }
    Key.Minus, Key.NumPadSubtract -> { -> model.zoomBy(-ZOOM_STEP, zoom) }
    Key.Zero, Key.NumPad0 -> model::fit
    else -> null
}

/** The arrows turn the page; in the continuous mode the page keys scroll the usual way. */
private fun pageShortcut(key: Key, model: ReaderModel): (() -> Unit)? = when {
    key == Key.DirectionRight || (key == Key.PageDown && !model.continuous) -> { -> model.goTo(model.page + 1) }
    key == Key.DirectionLeft || (key == Key.PageUp && !model.continuous) -> { -> model.goTo(model.page - 1) }
    else -> null
}

@Composable
private fun Header(model: ReaderModel, scope: CoroutineScope, onBack: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        onBack?.let {
            TextButton(it, Modifier.heightIn(min = TOUCH_TARGET).testTag("reader-back")) { Text("‹ Voltar") }
        }
        Text(model.info?.title ?: "Ler", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1)
        val window = LocalPdfWindow.current
        if (onBack != null && window != null) {
            TextButton(
                { window(ReaderTarget(model.target.materialId, model.page)) },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("reader-new-window"),
            ) { Text("Nova janela") }
        }
        if (model.opensOriginals) {
            TextButton(
                { scope.launch { model.openOriginal() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("reader-original"),
            ) { Text("Abrir no sistema") }
        }
    }
}

@Composable
private fun Action(label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag), enabled = enabled) { Text(label) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Toolbar(model: ReaderModel, shown: ShownZoom, search: FocusRequester, scope: CoroutineScope) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Action("‹", "reader-prev", model.page > 1) { model.goTo(model.page - 1) }
        PageField(model)
        Action("›", "reader-next", model.page < model.total) { model.goTo(model.page + 1) }
        Action("−", "reader-zoom-out", shown.value > MIN_ZOOM) { model.zoomBy(-ZOOM_STEP, shown.value) }
        Text("${(shown.value * PERCENT).toInt()}%", Modifier.testTag("reader-zoom"))
        Action("+", "reader-zoom-in", shown.value < MAX_ZOOM) { model.zoomBy(ZOOM_STEP, shown.value) }
        Action("Ajustar à largura", "reader-fit", model.zoom != null, model::fit)
        Action(if (model.continuous) "Uma página" else "Rolagem contínua", "reader-mode") { model.toggleContinuous() }
        Action(if (model.selection.active) "Parar de marcar" else "Marcar trecho", "reader-select") {
            model.selection.toggle()
        }
        OutlinedTextField(
            model.query,
            model::type,
            Modifier.width(PAGE_FIELD * 2).focusRequester(search).testTag("reader-query"),
            label = { Text("Buscar no PDF") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { scope.launch { model.search() } }),
        )
        Action("Buscar", "reader-search", model.query.isNotBlank()) { scope.launch { model.search() } }
        SearchResult(model)
    }
}

private const val PERCENT = 100

@Composable
private fun PageField(model: ReaderModel) {
    // What is being typed, until the person goes there; otherwise the field follows the page.
    var typed: String? by remember(model.page) { mutableStateOf(null) }
    OutlinedTextField(
        typed ?: model.page.toString(),
        { typed = it.filter(Char::isDigit) },
        Modifier.width(PAGE_FIELD).testTag("reader-page-field"),
        suffix = { Text("de ${model.total}") },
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
    Action("‹ achado", "reader-hit-prev") { model.moveHit(-1) }
    Action("achado ›", "reader-hit-next") { model.moveHit(1) }
}
