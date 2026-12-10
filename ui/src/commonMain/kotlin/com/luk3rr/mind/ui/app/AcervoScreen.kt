/*
 * Filename: AcervoScreen.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.acervo.ScanPhase
import com.luk3rr.mind.core.acervo.ScanProgress
import com.luk3rr.mind.core.sync.bookKey
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.GridScrollbar
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.SelectBox
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val CARD_WIDTH = 160.dp

/** The room at the side of the grid where its scroll bar is. */
private val SCROLLBAR_ROOM = 14.dp

/**
 * The Acervo: the books of a folder of the device, above the workspaces. It shows the catalog, reads it again when
 * asked and opens a book in the reader. [onBack] leaves it when it does not sit inside a workspace's menu.
 */
@Composable
fun AcervoScreen(
    model: AcervoModel,
    keyboardHints: Boolean,
    onBack: (() -> Unit)? = null,
    onDevices: (() -> Unit)? = null,
) {
    LaunchedEffect(model, model.root) { model.load() }
    val reading = model.reading
    if (reading != null) {
        val canWrite = model.view?.canWrite == true
        ReaderScreen(
            reading.model,
            reading.novo,
            canWrite,
            keyboardHints,
            Modifier.padding(Space.l),
            onBack = model::closeReading,
            onNewWindow = {
                model.openWindow(reading.book)
                model.closeReading()
            }.takeUnless { model.fixed },
        )
    } else {
        Column(Modifier.fillMaxSize().padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Header(model, onBack)
            model.problem?.let { Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("acervo-error")) }
            Additions(model)
            // Without a folder, the books other devices told about are listed all the same.
            val empty = model.view?.books.isNullOrEmpty()
            if (model.root == null && empty) FolderChoice(model) else Catalog(model, onDevices)
        }
    }
    model.details?.let { BookDetailsDialog(it, model::closeDetails) }
}

@Composable
private fun Header(model: AcervoModel, onBack: (() -> Unit)?) {
    var asking by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        onBack?.let {
            TextButton(it, Modifier.heightIn(min = TOUCH_TARGET).testTag("acervo-back")) { Text("‹ Voltar") }
        }
        Text(
            "Acervo",
            Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium,
        )
        val picker = LocalBookPicker.current
        if (model.fixed && picker != null) {
            Button(
                { model.copies.add(picker) },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("acervo-add"),
                enabled = model.copies.adding == null && model.view?.canWrite != false,
            ) { Text("Adicionar PDF") }
        }
        if (model.root != null && !model.fixed) {
            if (model.scanning) {
                OutlinedButton(model::cancelScan, Modifier.testTag("acervo-cancel")) { Text("Cancelar leitura") }
            } else {
                val reachable = model.view?.folderAvailable != false
                OutlinedButton(
                    model::startScan,
                    Modifier.testTag("acervo-rescan"),
                    enabled = reachable,
                ) { Text("Reescanear") }
            }
            TextButton({ asking = true }, Modifier.testTag("acervo-change-folder")) { Text("Mudar pasta") }
        } else if (!model.fixed && model.view?.books?.isNotEmpty() == true) {
            TextButton({ asking = true }, Modifier.testTag("acervo-change-folder")) { Text("Escolher pasta") }
        }
    }
    if (asking) ChangeFolderDialog(model) { asking = false }
}

/** What is being added now, and what the last addition did. */
@Composable
private fun Additions(model: AcervoModel) {
    model.copies.adding?.let { Text("Copiando “$it”…", Modifier.testTag("acervo-adding")) }
    model.copies.notice?.let { notice ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(notice, Modifier.weight(1f).testTag("acervo-notice"))
            TextButton(model.copies::dismissNotice, Modifier.testTag("acervo-notice-close")) { Text("Fechar") }
        }
    }
}

/** The sentence under the title: how many books, from which folder and what was left out. */
private fun summaryOf(model: AcervoModel): String {
    val total = model.view?.books?.size ?: 0
    val ignored = model.report?.otherFormats.orEmpty().entries.sortedBy { it.key }
        .joinToString(", ") { "${it.value} ${it.key.uppercase()}" }
    val books = if (total == 1) "1 livro" else "$total livros"
    val hidden = model.view?.books?.count { it.hidden } ?: 0
    return buildString {
        when {
            model.fixed -> {
                val here = model.view?.books.orEmpty().filter { it.here }
                append("$books · ${here.size} neste aparelho (${bookSizeLabel(here.sumOf { it.size })})")
                model.free?.let { append(" · ${bookSizeLabel(it)} livres") }
            }

            model.root == null -> append("$books · escolha a pasta do Acervo para baixar")

            else -> append("$books em ${model.root}")
        }
        if (hidden > 0) append(if (hidden == 1) " · 1 oculto" else " · $hidden ocultos")
        if (ignored.isNotEmpty()) append(" · outros formatos ignorados: $ignored")
    }
}

private fun progressText(progress: ScanProgress) = when (progress.phase) {
    ScanPhase.LISTING -> "Procurando PDFs na pasta…"
    ScanPhase.COMPARING -> "Comparando com o catálogo…"
    ScanPhase.READING -> "Lendo os livros novos: ${progress.done} de ${progress.total}"
}

@Composable
private fun Catalog(model: AcervoModel, onDevices: (() -> Unit)?) {
    val view = model.view
    if (view == null) {
        Text("Carregando o catálogo…")
        return
    }
    Text(summaryOf(model), Modifier.testTag("acervo-summary"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (model.root != null && !view.folderAvailable) FolderAway(model)
    model.progress?.let { Text(progressText(it), Modifier.testTag("acervo-progress")) }
    Controls(model, view.books.isNotEmpty())
    val shown = remember(view.books, model.query, model.order, model.filter) {
        visibleBooks(view.books, model.query, model.order, model.filter)
    }
    when {
        view.books.isEmpty() && !model.scanning -> EmptyCatalog(model.fixed, onDevices)

        shown.isEmpty() && view.books.isNotEmpty() ->
            Text(
                when {
                    model.query.isNotBlank() -> "Nenhum livro com essas palavras."
                    model.filter == BookFilter.HIDDEN -> "Nenhum livro oculto."
                    model.filter == BookFilter.HERE -> "Nenhum livro neste aparelho ainda."
                    else -> "Todos os livros estão ocultos. Escolha “Mostrar: Ocultos” para vê-los."
                },
                Modifier.testTag("acervo-no-match"),
            )

        else -> Books(model, shown, view.canWrite)
    }
}

@Composable
private fun EmptyCatalog(fixed: Boolean, onDevices: (() -> Unit)?) {
    Card(Modifier.fillMaxWidth().testTag("acervo-empty")) {
        Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            if (fixed) {
                Text(
                    "Nenhum livro ainda. Os livros dos aparelhos pareados aparecem aqui depois da sincronização, e " +
                        "“Adicionar PDF” põe no Acervo um livro deste aparelho.",
                )
                onDevices?.let { OutlinedButton(it, Modifier.testTag("acervo-devices")) { Text("Dispositivos") } }
            } else {
                Text(
                    "Não há PDFs nesta pasta (ou nas pastas dentro dela). Use “Reescanear” depois de colocar " +
                        "livros nela.",
                )
            }
        }
    }
}

@Composable
private fun FolderAway(model: AcervoModel) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth().testTag("acervo-away")) {
        Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(
                "A pasta ${model.root} não está acessível agora (disco desmontado ou pasta movida). " +
                    "Seus livros e o progresso continuam guardados; nada foi removido.",
            )
            OutlinedButton({ scope.launch { model.load() } }, Modifier.testTag("acervo-retry")) {
                Text("Tentar de novo")
            }
        }
    }
}

@Composable
private fun Controls(model: AcervoModel, any: Boolean) {
    if (!any) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        OutlinedTextField(
            model.query,
            { model.query = it },
            Modifier.widthIn(min = 240.dp).testTag("acervo-search"),
            placeholder = { Text("Buscar por título ou autor") },
            singleLine = true,
        )
        ChoiceBox("Ordem", "acervo-order", BookOrder.entries, model.order, { it.label }, { it.key }, model::orderBy)
        ChoiceBox("Mostrar", "acervo-show", BookFilter.entries, model.filter, { it.label }, { it.key }, model::show)
    }
}

/** A [SelectBox] with the list of its [choices] under it. */
@Composable
private fun <T> ChoiceBox(
    title: String,
    tag: String,
    choices: List<T>,
    current: T,
    label: (T) -> String,
    key: (T) -> String,
    choose: (T) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        SelectBox(title, label(current), { menu = true }, Modifier.testTag(tag))
        DropdownMenu(menu, { menu = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    { Text(label(choice)) },
                    {
                        choose(choice)
                        menu = false
                    },
                    Modifier.testTag("$tag-${key(choice)}"),
                )
            }
        }
    }
}

@Composable
private fun Books(model: AcervoModel, books: List<com.luk3rr.mind.core.acervo.BookView>, canWrite: Boolean) {
    var action: BookAction? by remember { mutableStateOf(null) }
    val scope = rememberCoroutineScope()
    val queue = model.queue?.collectAsState()
    val transfers = queue?.value?.files.orEmpty().associateBy { it.key }
    val grid = model.grid
    val away by remember(grid) {
        derivedStateOf {
            grid.firstVisibleItemIndex > 0 ||
                grid.firstVisibleItemScrollOffset > 0
        }
    }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Adaptive(CARD_WIDTH),
            Modifier.fillMaxSize().padding(end = SCROLLBAR_ROOM).testTag("acervo-books"),
            state = grid,
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            items(books, key = { it.uid }) { book ->
                val actions = BookActions(
                    open = { model.open(book) },
                    openWindow = { model.openWindow(book) },
                    details = { scope.launch { model.showDetails(book) } },
                    rename = { action = BookAction.Rename(book) },
                    restoreName = { scope.launch { model.rename(book, null) } },
                    toggleHidden = { scope.launch { model.setHidden(book, !book.hidden) } },
                    reset = { action = BookAction.Reset(book) },
                    remove = { action = BookAction.Remove(book) },
                    fetch = { action = BookAction.Fetch(book) },
                    cancel = { scope.launch { model.copies.cancel(book) } },
                    removeCopy = { action = BookAction.RemoveCopy(book) },
                )
                BookCard(book, model, canWrite, actions, transfers[bookKey(book.uid)])
            }
        }
        GridScrollbar(grid, Modifier.align(Alignment.CenterEnd).fillMaxHeight().testTag("acervo-scrollbar"))
        if (away) {
            OutlinedButton(
                { scope.launch { grid.animateScrollToItem(0) } },
                Modifier.align(Alignment.BottomEnd).padding(end = SCROLLBAR_ROOM + Space.m, bottom = Space.m)
                    .testTag("acervo-top"),
            ) { Text("↑ Voltar ao topo") }
        }
    }
    when (val chosen = action) {
        null -> Unit
        is BookAction.Rename -> RenameDialog(chosen.book, model) { action = null }
        is BookAction.Fetch -> FetchDialog(chosen.book, model) { action = null }
        is BookAction.RemoveCopy -> RemoveCopyDialog(chosen.book, model) { action = null }
        else -> BookActionDialog(chosen, model) { action = null }
    }
}
