/*
 * Filename: PdfPicker.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.acervo.BookStatus
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.listing.sliceOf
import com.luk3rr.mind.core.listing.sortedByName
import com.luk3rr.mind.ui.controls.NameTip
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.rememberCutText
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private const val RECENT_SHOWN = 5
private val LIST_HEIGHT = 360.dp

/** One PDF that can be opened: a book of the Acervo ([book]) or a material of the open workspace. */
internal data class PdfChoice(
    val key: PdfKey,
    val title: String,
    val detail: String,
    /** What the search looks into besides the title. */
    val author: String = "",
    val book: BookView? = null,
)

internal data class PdfGroup(val title: String, val choices: List<PdfChoice>)

/** The books that open on this device: visible, with the file here and not refused by the reader. */
internal fun bookChoices(books: List<BookView>): List<PdfChoice> = books
    .filter { !it.hidden && it.here && (it.status == BookStatus.OK || it.status == BookStatus.NEW) }
    .map { book ->
        val place = readingPlaceLabel(book.page, book.pages)
        val detail = listOfNotNull("Acervo", book.author.ifBlank { null }, place).joinToString(" · ")
        PdfChoice(PdfKey.Book(book.uid), book.title, detail, book.author, book)
    }

/** The PDF materials of [workspace] whose original file is on this device. */
internal fun materialChoices(
    workspace: WorkspaceInfo,
    materials: List<MaterialView>,
    missing: List<Int>,
): List<PdfChoice> = materials
    .filter { it.kind == "pdf" && it.id !in missing }
    .map {
        val place = readingPlaceLabel(it.lastPage, it.pageCount)
        val detail = listOfNotNull("${workspace.name} · material", place).joinToString(" · ")
        PdfChoice(PdfKey.Material(workspace.id, it.id), it.title, detail)
    }

/**
 * What the picker lists under [query]: first the last PDFs shown on this device that are closed by now ([recent], most
 * recent first), then the other materials and books, by name. Every word of the query must be in the title or the
 * author, ignoring case and accents.
 */
internal fun pdfGroups(
    materials: List<PdfChoice>,
    books: List<PdfChoice>,
    recent: List<PdfKey>,
    open: Set<PdfKey>,
    query: String,
    workspace: String?,
): List<PdfGroup> {
    val byKey = (materials + books).associateBy { it.key }
    val lately = recent.filter { it !in open }.mapNotNull(byKey::get).take(RECENT_SHOWN)
    val above = lately.map { it.key }.toSet()
    fun found(choices: List<PdfChoice>) =
        sliceOf(choices, query, 1, choices.size.coerceAtLeast(1)) { "${it.title} ${it.author}" }.matched
    fun rest(choices: List<PdfChoice>) = found(choices.filter { it.key !in above }).sortedByName { it.title }
    return listOf(
        PdfGroup("Recentes", found(lately)),
        PdfGroup("Materiais de ${workspace.orEmpty()}", rest(materials)),
        PdfGroup("Livros do Acervo", rest(books)),
    ).filter { it.choices.isNotEmpty() }
}

/**
 * The picker over the screens, while it was asked for. [workspace] is the open one, whose materials are listed besides
 * the books; `null` over the screens that have none.
 */
@Composable
internal fun PdfPickerHost(model: AppModel, workspace: WorkspaceInfo?, keyboardHints: Boolean) {
    val pdfs = model.pdfs
    if (!pdfs.picking) return
    val openMaterial = LocalPdfReader.current
    var materials by remember { mutableStateOf<List<PdfChoice>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(model, workspace) {
        if (model.acervo.available) model.acervo.load()
        val library = model.core?.library
        if (workspace != null && library != null && openMaterial != null) {
            val input = WorkspaceOnlyInput(workspace.id)
            val listed = (library.list(input) as? Result.Ok)?.data?.materials.orEmpty()
            val missing = (library.missingOriginals(input) as? Result.Ok)?.data?.materialIds.orEmpty()
            materials = materialChoices(workspace, listed, missing)
        }
        loading = false
    }
    val view = model.acervo.view
    val books = if (view?.folderAvailable == true) bookChoices(view.books) else emptyList()
    val open = pdfs.tabs.map { it.key }.toSet()
    PickerDialog(
        groups = { query -> pdfGroups(materials, books, pdfs.recent, open, query, workspace?.name) },
        open = open,
        loading = loading,
        keyboardHints = keyboardHints,
        onClose = { pdfs.picking = false },
    ) { choice ->
        pdfs.picking = false
        when (val key = choice.key) {
            is PdfKey.Book -> choice.book?.let(model::openBook)
            is PdfKey.Material -> openMaterial?.invoke(ReaderTarget(key.materialId))
        }
    }
}

/** A search field over the list: the arrows choose a PDF and Enter opens it. */
@Composable
private fun PickerDialog(
    groups: (String) -> List<PdfGroup>,
    open: Set<PdfKey>,
    loading: Boolean,
    keyboardHints: Boolean,
    onClose: () -> Unit,
    onPick: (PdfChoice) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(0) }
    val shown = groups(query)
    val choices = shown.flatMap { it.choices }
    val list = rememberLazyListState()
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Abrir outro PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                OutlinedTextField(
                    query,
                    {
                        query = it
                        chosen = 0
                    },
                    Modifier.fillMaxWidth().focusRequester(focus).testTag("picker-query").onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionDown -> chosen = (chosen + 1).coerceAtMost(choices.lastIndex).coerceAtLeast(0)
                            Key.DirectionUp -> chosen = (chosen - 1).coerceAtLeast(0)
                            Key.Enter -> choices.getOrNull(chosen)?.let(onPick)
                            else -> return@onPreviewKeyEvent false
                        }
                        true
                    },
                    placeholder = { Text("Buscar por título ou autor") },
                    singleLine = true,
                )
                // Asked from inside the dialog, and not on a tablet, where the keyboard would cover the list.
                LaunchedEffect(Unit) { if (keyboardHints) focus.requestFocus() }
                when {
                    // Only a keyboard chooses one before it is opened.
                    choices.isNotEmpty() ->
                        Choices(shown, choices.getOrNull(chosen)?.key.takeIf { keyboardHints }, open, list, onPick)

                    loading -> Text("Carregando…")

                    query.isBlank() -> Text("Nenhum PDF para abrir. Adicione um livro ao Acervo ou um material.")

                    else -> Text("Nenhum PDF com esse nome.")
                }
            }
        },
        confirmButton = { TextButton(onClose, Modifier.testTag("picker-close")) { Text("Fechar") } },
    )
    LaunchedEffect(chosen) {
        // The rows of the list are the names of the groups and their choices, in order.
        val rows = shown.flatMap { group -> listOf<PdfChoice?>(null) + group.choices }
        val row = rows.indexOfFirst { it != null && it.key == choices.getOrNull(chosen)?.key }
        val visible = list.layoutInfo.visibleItemsInfo
        val whole = visible.drop(1).dropLast(1).any { it.index == row }
        if (row >= 0 && !whole) list.scrollToItem((row - 1).coerceAtLeast(0))
    }
}

@Composable
private fun Choices(
    groups: List<PdfGroup>,
    chosen: PdfKey?,
    open: Set<PdfKey>,
    state: LazyListState,
    onPick: (PdfChoice) -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = LIST_HEIGHT), state) {
        groups.forEach { group ->
            item {
                Text(
                    group.title,
                    Modifier.padding(horizontal = Space.s, vertical = Space.xs),
                    color = muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            itemsIndexed(group.choices) { _, choice ->
                val raised = if (choice.key == chosen) {
                    Modifier.background(LocalPalette.current.raised, MaterialTheme.shapes.small)
                } else {
                    Modifier
                }
                Column(
                    Modifier.fillMaxWidth().then(raised).clickable { onPick(choice) }.heightIn(min = TOUCH_TARGET)
                        .padding(horizontal = Space.s, vertical = Space.xs).testTag(tagOf(choice.key)),
                ) {
                    val cut = rememberCutText(choice.title)
                    NameTip(choice.title, cut) {
                        Text(choice.title, maxLines = 1, overflow = TextOverflow.Ellipsis, onTextLayout = cut::read)
                    }
                    Text(
                        if (choice.key in open) "${choice.detail} · aberto" else choice.detail,
                        color = muted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun tagOf(key: PdfKey): String = when (key) {
    is PdfKey.Book -> "picker-book-${key.uid}"
    is PdfKey.Material -> "picker-material-${key.materialId}"
}
