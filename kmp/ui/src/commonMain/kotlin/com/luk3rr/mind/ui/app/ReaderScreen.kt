/*
 * Filename: ReaderScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.SidePanelLayout
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.hasRoomForSidePanel
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long a page stays on screen before it is remembered as where the person is. */
private const val SAVE_AFTER_MS = 800L

/** The zoom on screen, which the reader of pages reports so the buttons step from it. */
internal class ShownZoom {
    var value by mutableStateOf(1f)
}

/** What the screen hands to the open document. */
private class PdfControls(
    val canWrite: Boolean,
    val keyboardHints: Boolean,
    val shown: ShownZoom,
    val search: FocusRequester,
)

/** The open document: the toolbar, what was marked, the side panel with the pages beside it and where the person is. */
@Composable
private fun OpenPdf(model: ReaderModel, novo: NovoItemModel, controls: PdfControls, modifier: Modifier) {
    val info = model.info ?: return
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val overlay = !hasRoomForSidePanel(maxWidth)
        val open = model.side.shown ?: !overlay
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            ReaderToolbar(model, ToolbarState(open, controls.shown, controls.search, controls.keyboardHints), scope)
            model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
            SelectionPanel(model, novo, controls.canWrite)
            novo.created?.let { Text(it, Modifier.testTag("reader-created")) }
            if (model.selection.attached) Text("Imagem anexada ao item.", Modifier.testTag("reader-attached"))
            SidePanelLayout(
                open,
                overlay,
                dismiss = { model.side.shown = false },
                panel = { ReaderSidePanel(model) { if (overlay) model.side.shown = false } },
                Modifier.weight(1f).fillMaxWidth(),
            ) { ReaderPages(model, info, controls.shown, Modifier.fillMaxSize()) }
            Text(
                "Página ${model.page} de ${model.total}" +
                    if (controls.keyboardHints) " · ← → mudam de página, Ctrl + e − o zoom, Ctrl F busca" else "",
                Modifier.testTag("reader-position"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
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
    // The keys of the reader keep working after the way of reading or the panel changes.
    LaunchedEffect(model.info, model.continuous, model.side.shown) { if (model.info != null) keys.requestFocus() }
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
            else -> OpenPdf(model, novo, PdfControls(canWrite, keyboardHints, shown, search), Modifier.weight(1f))
        }
    }
    ReaderDialogs(model, novo, scope)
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
