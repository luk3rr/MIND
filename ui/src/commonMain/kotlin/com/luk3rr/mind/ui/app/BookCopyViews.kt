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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.sync.FileStage
import com.luk3rr.mind.core.sync.FileState
import com.luk3rr.mind.ui.controls.Button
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

/** The part of a card that tells where the file is and offers to fetch it. */
@Composable
internal fun CopyState(book: BookView, model: AcervoModel, transfer: FileState?, onFetch: () -> Unit) {
    val palette = LocalPalette.current
    val tag = "book-copy-${book.uid}"
    when {
        book.wished -> Wished(book, model, transfer)

        book.here && model.fixed -> Line(CopyLine("✓ Neste aparelho", palette.success), tag)

        book.here && book.managed -> Line(CopyLine("Baixado em ${book.relPath.substringBeforeLast('/', "")}/"), tag)

        book.here -> Unit

        book.elsewhere.isEmpty() -> Line(CopyLine("Nenhum aparelho tem o arquivo", palette.warning), tag)

        else -> {
            Line(CopyLine("Em " + book.elsewhere.joinToString(", ")), tag)
            CardButton("Baixar · ${bookSizeLabel(book.size)}", "book-fetch-${book.uid}", onFetch)
        }
    }
}

/** A book that was asked for: how far it is, and what may be done about it. */
@Composable
private fun Wished(book: BookView, model: AcervoModel, transfer: FileState?) {
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    if (transfer?.stage == FileStage.FETCHING && transfer.size > 0) {
        LinearProgressIndicator({ transfer.done.toFloat() / transfer.size }, Modifier.fillMaxWidth())
    }
    val color = when (transfer?.stage) {
        FileStage.FAILED -> palette.danger
        FileStage.NO_SPACE -> palette.warning
        else -> palette.info
    }
    Line(CopyLine(wishedText(book, transfer), color), "book-copy-${book.uid}")
    if (transfer?.stage == FileStage.FAILED || transfer?.stage == FileStage.NO_SPACE) {
        CardButton("Tentar de novo", "book-retry-${book.uid}") { scope.launch { model.copies.ask(book) } }
    } else {
        CardButton("Cancelar", "book-cancel-${book.uid}") { scope.launch { model.copies.cancel(book) } }
    }
}

@Composable
private fun Line(line: CopyLine, tag: String) {
    Text(
        line.text,
        Modifier.testTag(tag),
        style = MaterialTheme.typography.bodySmall,
        color = line.color ?: MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
        "O PDF de “${book.title}” (${bookSizeLabel(book.size)}) sai deste aparelho. Ele continua em " +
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
            Button(
                {
                    scope.launch {
                        problem = model.copies.remove(book)
                        if (problem == null) onClose()
                    }
                },
                Modifier.testTag("book-confirm"),
                colors = if (only) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) { Text(if (only) "Apagar a única cópia" else "Remover cópia") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}
