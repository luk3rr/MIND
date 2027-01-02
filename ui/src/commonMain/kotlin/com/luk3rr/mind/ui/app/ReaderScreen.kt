/*
 * Filename: ReaderScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.HelpGroup
import com.luk3rr.mind.ui.controls.HelpHint
import com.luk3rr.mind.ui.controls.PanelResize
import com.luk3rr.mind.ui.controls.SidePanelLayout
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.hasRoomForSidePanel
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val READER_HELP = listOf(
    HelpGroup(
        "Seleção",
        listOf(
            "arrastar" to "selecionar texto",
            "duplo e triplo clique" to "palavra e linha",
            "Alt + arrastar" to "selecionar uma área",
            "Ctrl+C" to "copiar",
            "Esc" to "limpar a seleção",
        ),
    ),
    HelpGroup(
        "Navegação",
        listOf("← → ou h l" to "página anterior e seguinte", "j k" to "rolar", "gg G" to "início e fim do documento"),
    ),
    HelpGroup(
        "PDFs abertos",
        listOf(
            "Ctrl+T" to "abrir outro",
            "Ctrl+Tab e Ctrl+Shift+Tab" to "próximo e anterior",
            "Ctrl+W" to "fechar",
        ),
    ),
    HelpGroup(
        "Modo leitura",
        listOf("F" to "ligar e desligar", "Shift+F" to "modo foco (tela cheia)", "Esc" to "sair"),
    ),
    HelpGroup(
        "Anotações",
        listOf(
            "A" to "ligar e desligar a escrita",
            "botão direito" to "apagar enquanto segura",
            "Ctrl+Z e Ctrl+Shift+Z" to "desfazer e refazer",
            "Delete" to "apagar o que está selecionado",
            "Esc" to "sair da escrita",
        ),
    ),
    HelpGroup("Busca", listOf("/" to "buscar no PDF", "n N" to "próxima e anterior ocorrência")),
    HelpGroup(
        "Zoom (em EPUB e MOBI, o tamanho da letra)",
        listOf(
            "Ctrl + e Ctrl −" to "aumentar e diminuir",
            "Ctrl + roda do mouse" to "aumentar e diminuir",
            "Ctrl 0" to "ajustar à janela ou voltar à letra padrão",
        ),
    ),
)

/** How long a page stays on screen before it is remembered as where the person is. */
private const val SAVE_AFTER_MS = 800L
private const val PERCENT = 100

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
    val reader: FocusRequester,
    val view: ReadingView,
)

/** The open document: the toolbar, what was marked, the side panel with the pages beside it and where the person is. */
@Composable
private fun OpenPdf(model: ReaderModel, novo: NovoItemModel, controls: PdfControls, modifier: Modifier) {
    val info = model.info ?: return
    val scope = rememberCoroutineScope()
    val view = controls.view
    val reading = view.reading
    // Selecting something puts the floating bar of the reading mode out of the way.
    LaunchedEffect(model.selection.hasMarked) { if (model.selection.hasMarked) view.hideControls() }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val overlay = !hasRoomForSidePanel(maxWidth)
        val open = !reading && (model.side.shown ?: !overlay)
        // The back button of Android closes the panel over the pages, then lets the selection go, then the reader.
        val covering = overlay && open
        SystemBack(enabled = covering || model.selection.hasSomething) {
            if (covering) model.side.shown = false else model.selection.clear()
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            val toolbar = ToolbarState(open, controls.shown, controls.search, controls.keyboardHints, controls.reader)
            // A narrow window of a computer keeps every button: a phone has fingers for the zoom.
            val narrow = this@BoxWithConstraints.maxWidth < PHONE_READER && !controls.keyboardHints
            if (!reading) Controls(model, toolbar, scope, narrow)
            val time = offerMissedTime(model)
            Outcomes(model, novo)
            SidePanelLayout(
                open,
                overlay,
                dismiss = { model.side.shown = false },
                panel = { ReaderSidePanel(model) { if (overlay) model.side.shown = false } },
                Modifier.weight(1f).fillMaxWidth(),
                resize = PanelResize(model.panelWidth, "reader-panel"),
            ) {
                ArrangedBook(model, Modifier.fillMaxSize()) {
                    ReaderPages(model, info, controls.shown, Modifier.fillMaxSize()) {
                        if (view.reading) view.toggleControls()
                    }
                    SelectionOverlay(model, novo, controls.canWrite, controls.keyboardHints, !reading)
                    if (reading) ReadingOverlay(model, view, time)
                    InkBar(model.ink, model.page, view, controls.keyboardHints)
                }
            }
            if (!reading) Position(model, controls.keyboardHints, narrow, time)
        }
    }
}

/** The controls over the pages, fewer on a phone. */
@Composable
private fun Controls(model: ReaderModel, state: ToolbarState, scope: CoroutineScope, narrow: Boolean) {
    if (narrow) ReaderCompactBar(model, state, scope) else ReaderToolbar(model, state, scope)
}

/** What came of the last thing done: an error, the item made or the picture attached. */
@Composable
private fun Outcomes(model: ReaderModel, novo: NovoItemModel) {
    model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
    model.notice?.let { Notice(it, LocalPalette.current.warning) }
    novo.created?.let { Text(it, Modifier.testTag("reader-created")) }
    if (model.selection.attached) Text("Imagem anexada ao item.", Modifier.testTag("reader-attached"))
}

/** The timer of the reading, with the offer of what was not counted shown where this is called. */
@Composable
private fun offerMissedTime(model: ReaderModel): ReadingTime? {
    val time = watchTimer(model) { model.readingTime() }
    MissedTimeOffer(time?.timer, model::answerMissed)
    return time
}

/** The strip under the pages: where the person is and, on a desktop, the help of the keys. */
@Composable
private fun Position(model: ReaderModel, keyboardHints: Boolean, narrow: Boolean, time: ReadingTime?) {
    // On a phone the line of the position has no room left, so the time goes over it.
    if (narrow) Box(Modifier.fillMaxWidth(), Alignment.Center) { ReadingTimes(time) }
    // Elsewhere a long chapter title or a narrow window sends the time to a line of its own instead of cutting it.
    FlowRow(
        if (narrow) Modifier.fillMaxWidth() else Modifier,
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (narrow) Space.s else Space.l),
    ) {
        // On a phone the arrows are down here, under the thumbs.
        if (narrow) ToolbarAction("‹", "reader-prev", model.page > 1) { model.goTo(model.page - 1) }
        Text(
            positionLabel(model, narrow),
            if (narrow) Modifier.weight(1f).testTag("reader-position") else Modifier.testTag("reader-position"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = if (narrow) TextAlign.Center else null,
        )
        if (narrow) ToolbarAction("›", "reader-next", model.page < model.total) { model.goTo(model.page + 1) }
        if (!narrow) ReadingTimes(time)
        if (keyboardHints) HelpHint("Atalhos e gestos do leitor", READER_HELP, Modifier.testTag("reader-help"))
    }
}

/** Where the person is: the page of a PDF; of a flowing book also how far it is and the chapter. */
private fun positionLabel(model: ReaderModel, narrow: Boolean): String {
    if (!model.flowing) return "Página ${model.page} de ${model.total}"
    val chapter = model.outline.lastOrNull { it.page <= model.page }?.title
    val percent = if (model.total > 0) (model.page * PERCENT.toDouble() / model.total).roundToInt() else 0
    val pages = "p. ${model.page} de ${model.total} nesta tela".takeUnless { narrow }
    return listOfNotNull("$percent%", chapter, pages).joinToString(" · ")
}

/** What the drawing over the document needs while the reader is up. */
@Composable
private fun InkEffects(model: ReaderModel, canWrite: Boolean) {
    LaunchedEffect(model, canWrite, model.flowing) { model.ink.allowed = canWrite && !model.flowing }
    LaunchedEffect(model, model.ink.settings.arrivals) { model.loadInk() }
    // Starting to write lets the text selected go.
    LaunchedEffect(model.ink.writing) { if (model.ink.writing) model.selection.clear() }
    InkTimers(model.ink)
}

/** Reads the original PDF of a material inside the app: pages, zoom, search and the cited passage. */
@Composable
fun ReaderScreen(
    model: ReaderModel,
    novo: NovoItemModel,
    canWrite: Boolean,
    keyboardHints: Boolean,
    modifier: Modifier = Modifier,
    /** Whether the controls are around the pages; a window of its own has a state of its own. */
    view: ReadingView = remember { ReadingView() },
    /** What goes over the document inside the app (the tabs); a window of its own shows the title. */
    header: (@Composable () -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val keys = remember { FocusRequester() }
    val search = remember { FocusRequester() }
    val shown = remember { ShownZoom() }
    val clipboard = LocalClipboard.current
    val copy: () -> Unit = {
        model.selection.passage?.let { scope.launch { clipboard.setClipEntry(textClip(it.text)) } }
    }
    val shortcuts = remember(model, view) { ReaderKeys(model, search, scope, { shown.value }, view) { copy() } }
    LaunchedEffect(model) { model.load() }
    InkEffects(model, canWrite)
    LaunchedEffect(model, model.page, model.total, model.zoom, model.continuous) {
        if (model.total > 0) {
            model.interact()
            delay(SAVE_AFTER_MS)
            if (canWrite) model.savePosition()
        }
    }
    // The picker of another PDF takes the focus, which comes back when it is dismissed.
    val picking = LocalPdfActions.current?.pdfs?.picking == true
    // The keys of the reader keep working after the way of reading or the panel changes.
    LaunchedEffect(model.info, model.continuous, model.side.shown, view.reading, picking) {
        // Leaving the reading mode to search leaves the focus on the field.
        if (model.info != null && !model.typing && !picking) keys.requestFocus()
    }
    // Esc and the back button of Android leave the reading mode before they close the reader.
    SystemBack(enabled = view.reading) { view.leave() }
    // And the writing before that.
    SystemBack(enabled = model.ink.writing) { model.ink.write(false) }
    val presence = Modifier.studyPresence(model, model::touched, model::leave)
    Column(
        modifier.fillMaxSize().then(presence).focusRequester(keys).onFocusChanged {
            if (!it.hasFocus) shortcuts.release()
        }
            .onKeyEvent { shortcuts.handle(it) }.takeFocusOnPress(keys).focusable().testTag("reader"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // A PDF that does not open keeps its header, which is the way out of it.
        if (!view.reading || model.failure != null) {
            if (header != null) header() else Header(model, view, keyboardHints, scope)
        }
        val info = model.info
        when {
            model.failure != null -> Notice(checkNotNull(model.failure), MaterialTheme.colorScheme.error)

            info == null -> Opening(model, Modifier.weight(1f))

            else -> OpenPdf(
                model,
                novo,
                PdfControls(canWrite, keyboardHints, shown, search, keys, view),
                Modifier.weight(1f),
            )
        }
    }
    ReaderDialogs(model, novo, scope)
}

/** What shows until there are pages: a flowing book is laid out for the area it is shown in. */
@Composable
private fun Opening(model: ReaderModel, modifier: Modifier) {
    ArrangedBook(model, modifier.fillMaxWidth()) {
        Text(if (model.flowing) "Abrindo o livro…" else "Abrindo o PDF…")
    }
}

/**
 * A click anywhere in the reader gives it the focus back, so that the keys work after a field was used: it only
 * looks at the click (a field that is clicked takes the focus again) and leaves it to whatever is clicked.
 */
private fun Modifier.takeFocusOnPress(keys: FocusRequester) = pointerInput(keys) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type == PointerEventType.Press) keys.requestFocus()
        }
    }
}

@Composable
private fun Header(model: ReaderModel, view: ReadingView, keyboardHints: Boolean, scope: CoroutineScope) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(model.info?.title ?: "Ler", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1)
        ReadingButton(view, enabled = model.info != null, keyboardHints = keyboardHints)
        if (model.opensOriginals) {
            TextButton(
                { scope.launch { model.openOriginal() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("reader-original"),
            ) { Text("Abrir no sistema") }
        }
    }
}
