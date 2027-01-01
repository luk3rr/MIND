/*
 * Filename: BookCopyViews.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.sync.FileStage
import com.luk3rr.mind.core.sync.FileState
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private const val PERCENT = 100

/** Where the file of a book is, in the words of the card. */
internal data class CopyLine(val text: String, val color: Color? = null)

/** What the card says of a book that was asked for, given its place in the queue of files. */
internal fun wishedText(book: BookView, transfer: FileState?): String = when (transfer?.stage) {
    FileStage.FETCHING -> {
        val percent = if (transfer.size > 0) transfer.done * PERCENT / transfer.size else 0
        val from = transfer.from?.let { " de $it" }.orEmpty()
        "Baixando$from · $percent% de ${bookSizeLabel(transfer.size)}"
    }

    FileStage.QUEUED -> "Na fila · ${bookSizeLabel(book.size)}"

    FileStage.NO_SPACE -> "Sem espaço (${bookSizeLabel(book.size)})"

    FileStage.FAILED -> "Falhou: o arquivo não confere"

    FileStage.WAITING, FileStage.TOO_LARGE, null ->
        "Esperando " + book.elsewhere.joinToString(" ou ").ifEmpty { "um aparelho" }
}

/** What the card says of where the file of a book is, or `null` when there is nothing to say. */
@Composable
internal fun copyLine(book: BookView, fixed: Boolean, transfer: FileState?): CopyLine? {
    val palette = LocalPalette.current
    return when {
        book.wished -> CopyLine(
            wishedText(book, transfer),
            when (transfer?.stage) {
                FileStage.FAILED -> palette.danger
                FileStage.NO_SPACE -> palette.warning
                else -> palette.info
            },
        )

        book.here && fixed -> CopyLine("✓ Neste aparelho", palette.success)

        book.here && book.managed -> CopyLine("Baixado em ${book.relPath.substringBeforeLast('/', "")}/")

        book.here -> null

        book.elsewhere.isEmpty() -> CopyLine("Nenhum aparelho tem o arquivo", palette.warning)

        else -> CopyLine("Em " + book.elsewhere.joinToString(", "))
    }
}

/** The line of where the file is: always two lines tall, with or without a text. */
@Composable
internal fun CopyText(book: BookView, fixed: Boolean, transfer: FileState?) {
    val line = copyLine(book, fixed, transfer)
    Text(
        line?.text.orEmpty(),
        if (line == null) Modifier else Modifier.testTag("book-copy-${book.uid}"),
        style = MaterialTheme.typography.bodySmall,
        color = line?.color ?: MaterialTheme.colorScheme.onSurfaceVariant,
        minLines = 2,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** What may be done about a file that is not here: fetching it, cancelling or trying again, and how far it is. */
@Composable
internal fun CopyActions(
    book: BookView,
    model: AcervoModel,
    transfer: FileState?,
    onFetch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    Column(modifier.padding(Space.xs), horizontalAlignment = Alignment.CenterHorizontally) {
        when {
            book.wished -> {
                if (transfer?.stage == FileStage.FETCHING && transfer.size > 0) {
                    LinearProgressIndicator({ transfer.done.toFloat() / transfer.size }, Modifier.fillMaxWidth())
                }
                if (transfer?.stage == FileStage.FAILED || transfer?.stage == FileStage.NO_SPACE) {
                    CardButton("Tentar de novo", "book-retry-${book.uid}") { scope.launch { model.copies.ask(book) } }
                } else {
                    CardButton("Cancelar", "book-cancel-${book.uid}") { scope.launch { model.copies.cancel(book) } }
                }
            }

            !book.here && book.elsewhere.isNotEmpty() ->
                CardButton("Baixar · ${bookSizeLabel(book.size)}", "book-fetch-${book.uid}", onFetch)
        }
    }
}

@Composable
private fun CardButton(text: String, tag: String, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text(text) }
}

/** Confirms fetching a book; where no folder was chosen yet, asks for it first. */
@Composable
internal fun FetchDialog(book: BookView, model: AcervoModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var problem: String? by remember { mutableStateOf(null) }
    val fetch = {
        scope.launch {
            problem = model.copies.ask(book)
            if (problem == null) onClose()
        }
        Unit
    }
    val choosing = model.root == null
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (choosing) "Escolha a pasta do Acervo" else "Baixar neste aparelho") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                if (choosing) {
                    Text("O livro baixado é gravado em MIND/ dentro dela.")
                    FolderField(model, "", fetch)
                } else {
                    val where = book.elsewhere.joinToString(", ")
                    Text("“${book.title}” (${bookSizeLabel(book.size)}) está em $where.")
                    model.free?.let { Text("Sobram ${bookSizeLabel(it)} livres neste aparelho.") }
                }
                problem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("book-error"))
                }
            }
        },
        confirmButton = {
            if (!choosing) Button(fetch, Modifier.testTag("book-confirm")) { Text("Baixar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

/** Confirms removing the copy of this device, warning when it is the only one. */
@Composable
internal fun RemoveCopyDialog(book: BookView, model: AcervoModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var problem: String? by remember { mutableStateOf(null) }
    val only = book.elsewhere.isEmpty()
    val page = book.page?.let { ", com a página $it guardada" }.orEmpty()
    val note = if (only) {
        "Nenhum outro aparelho tem “${book.title}”. Removendo, o arquivo é perdido; o livro fica no catálogo sem " +
            "arquivo."
    } else {
        "O arquivo de “${book.title}” (${bookSizeLabel(book.size)}) sai deste aparelho. Ele continua em " +
            "${book.elsewhere.joinToString(", ")} e no catálogo$page."
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (only) "Única cópia" else "Remover deste aparelho") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(note)
                problem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("book-error"))
                }
            }
        },
        confirmButton = {
            DangerButton(
                {
                    scope.launch {
                        problem = model.copies.remove(book)
                        if (problem == null) onClose()
                    }
                },
                Modifier.testTag("book-confirm"),
                confirm = true,
                danger = only,
            ) { Text(if (only) "Apagar a única cópia" else "Remover cópia") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}
