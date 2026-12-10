/*
 * Filename: AcervoDialogs.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("MatchingDeclarationName") // the dialogs name the file; the action is only their input

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.acervo.BookDetails
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.acervo.TitleSource
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** What the person asked to do with a book that needs a confirmation. */
internal sealed interface BookAction {
    val book: BookView

    data class Reset(override val book: BookView) : BookAction

    data class Remove(override val book: BookView) : BookAction

    data class Rename(override val book: BookView) : BookAction

    data class Fetch(override val book: BookView) : BookAction

    data class RemoveCopy(override val book: BookView) : BookAction
}

/** The confirmation of an action over a book, which tells the person what it does and what it leaves alone. */
@Composable
internal fun BookActionDialog(action: BookAction, model: AcervoModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var problem: String? by remember { mutableStateOf(null) }
    val removing = action is BookAction.Remove
    val title = if (removing) "Remover do catálogo" else "Zerar progresso"
    val note = if (removing) {
        "“${action.book.title}” sai do Acervo em todos os aparelhos, com o progresso. As cópias que o MIND guardou " +
            "são apagadas; arquivos seus na pasta do Acervo não são tocados e voltam ao catálogo no próximo " +
            "reescaneamento."
    } else {
        "“${action.book.title}” volta à página 1, com o zoom e o modo de leitura de quando foi aberto pela " +
            "primeira vez."
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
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
                        problem = if (removing) model.remove(action.book) else model.resetProgress(action.book)
                        if (problem == null) onClose()
                    }
                },
                Modifier.testTag("book-confirm"),
                colors = if (removing) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) { Text(if (removing) "Remover" else "Zerar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

/** Gives a book a name of the person's own; it stays through every scan until "Voltar ao nome original". */
@Composable
internal fun RenameDialog(book: BookView, model: AcervoModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf(book.title) }
    var problem: String? by remember { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Renomear livro") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                OutlinedTextField(
                    typed,
                    { typed = it },
                    Modifier.fillMaxWidth().testTag("book-rename-field"),
                    label = { Text("Nome") },
                    singleLine = true,
                )
                Text(
                    "O nome fica mesmo depois de reescanear ou editar o PDF. O arquivo não é renomeado.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                problem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("book-error"))
                }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = model.rename(book, typed)
                        if (problem == null) onClose()
                    }
                },
                Modifier.testTag("book-rename-save"),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

private fun titleSourceLabel(source: String) = when (source) {
    TitleSource.CALIBRE -> "metadados do Calibre"
    TitleSource.PDF -> "título do PDF"
    TitleSource.CUSTOM -> "nome dado por você"
    else -> "nome do arquivo"
}

/** The facts of a book: where it is, how big, what its name came from. */
@Composable
internal fun BookDetailsDialog(details: BookDetails, onClose: () -> Unit) {
    val book = details.view
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Detalhes do livro") },
        text = {
            Column(Modifier.testTag("book-details"), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium)
                if (book.author.isNotEmpty()) Text("Autor: ${book.author}")
                if (book.hidden) Text("Oculto da biblioteca")
                if (book.here) Text("Arquivo: ${book.relPath}")
                val holders = listOfNotNull("este aparelho".takeIf { book.here }) + book.elsewhere
                Text("Arquivo em: " + holders.joinToString(", ").ifEmpty { "nenhum aparelho" })
                Text("Tamanho: ${bookSizeLabel(book.size)}")
                book.pages?.let { Text("Páginas: $it") }
                Text("Nome vindo de: ${titleSourceLabel(book.titleSource)}")
                bookStatusLabel(book.status)?.let { Text("Situação: $it") }
                Text("Progresso: ${bookProgressLabel(book)}")
            }
        },
        confirmButton = { Button(onClose, Modifier.testTag("book-details-close")) { Text("Fechar") } },
    )
}

private const val KILOBYTE = 1024L
private const val MEGABYTE = KILOBYTE * KILOBYTE
private const val GIGABYTE = MEGABYTE * KILOBYTE
private const val TENTH = 10L

/** A size in the unit that reads best. */
internal fun bookSizeLabel(bytes: Long): String = when {
    bytes >= GIGABYTE -> (bytes * TENTH / GIGABYTE).let { "${it / TENTH},${it % TENTH} GB" }
    bytes >= MEGABYTE -> (bytes * TENTH / MEGABYTE).let { "${it / TENTH},${it % TENTH} MB" }
    bytes >= KILOBYTE -> "${bytes / KILOBYTE} KB"
    else -> "$bytes B"
}
