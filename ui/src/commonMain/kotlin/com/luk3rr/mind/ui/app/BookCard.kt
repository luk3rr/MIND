/*
 * Filename: BookCard.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import com.luk3rr.mind.core.acervo.BookFormats
import com.luk3rr.mind.core.acervo.BookStatus
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.sync.FileState
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private const val GONE_ALPHA = 0.55f

/** What a book that cannot be read as usual is called on its card, or `null` for one that can. */
internal fun bookStatusLabel(status: String): String? = when (status) {
    BookStatus.MISSING -> "Arquivo não encontrado"
    BookStatus.LOCKED -> "Protegido por senha"
    BookStatus.BROKEN -> "Não foi possível abrir"
    BookStatus.NEW -> "Lendo o livro…"
    BookStatus.UNSUPPORTED -> "Formato ainda não aberto"
    else -> null
}

/** Where the person is in a book, in words. */
internal fun bookProgressLabel(book: BookView): String = readingProgressLabel(book.page, book.pages, book.read)

/** What can be done with a book of the card, behind the "Mais" button. */
internal class BookActions(
    val open: () -> Unit,
    val openWindow: () -> Unit,
    val details: () -> Unit,
    val rename: () -> Unit,
    val restoreName: () -> Unit,
    val toggleHidden: () -> Unit,
    val toggleRead: () -> Unit,
    val reset: () -> Unit,
    val remove: () -> Unit,
    val fetch: () -> Unit,
    val cancel: () -> Unit,
    val removeCopy: () -> Unit,
    val openAs: (format: String) -> Unit = {},
)

@Composable
internal fun BookCard(
    book: BookView,
    model: AcervoModel,
    canWrite: Boolean,
    actions: BookActions,
    transfer: FileState? = null,
    copyRoom: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val reachable = model.view?.folderAvailable != false
    val readable = book.here && reachable && book.status != BookStatus.UNSUPPORTED
    // A book of another device is not a problem: only one whose file should be here and cannot be read is faded.
    val dimmed = book.status == BookStatus.MISSING || (book.here && !reachable)
    // Touching a book that is elsewhere offers to fetch it; one that is here and cannot be opened only says why.
    val fetchable = !book.here && !book.wished && book.elsewhere.isNotEmpty() && canWrite
    val picture: ImageBitmap? by produceState<ImageBitmap?>(null, book.uid, book.coverReady, book.modifiedMs) {
        value = model.cover(book)
    }
    CoverCard(
        CoverFace(book.title, picture, "book-cover-${book.uid}", "book-title-${book.uid}"),
        menuOf(book, readable, model.fixed, canWrite, actions),
        "book-menu-${book.uid}",
        modifier.alpha(if (dimmed) GONE_ALPHA else 1f).testTag("book-${book.uid}"),
        Modifier.clickable(
            enabled = readable || fetchable,
            role = Role.Button,
            onClick = if (readable) actions.open else actions.fetch,
        ),
        subtitle = {
            CoverSubtitle(
                book.author,
                if (book.author.isEmpty()) Modifier else Modifier.testTag("book-author-${book.uid}"),
            )
        },
        state = { BookState(book) },
        // What only some books have goes over the cover, so it does not make their cards taller.
        overlay = {
            if (book.hidden) {
                Pill(
                    "Oculto",
                    MaterialTheme.colorScheme.onSurface,
                    Modifier.align(Alignment.TopEnd).padding(Space.xs)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .testTag("book-hidden-${book.uid}"),
                )
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                FormatMarks(book)
                CopyActions(book, model, transfer, actions.fetch, Modifier.align(Alignment.CenterHorizontally))
            }
        },
    ) {
        CoverProgress(progressLine(book))
        if (copyRoom) CopyText(book, model.fixed, transfer)
    }
}

/** The line of progress of the card: pages of a PDF, how far into a flowing book. */
private fun progressLine(book: BookView): String = if (book.format in BookFormats.FLOWING && book.here) {
    book.percent?.let { "$it%" } ?: if (book.read) "" else "Não aberto"
} else {
    cardProgressLabel(book.page, book.pages, book.read, bookStatusLabel(book.status) != null)
}

/** The formats the book has, the one that opens when it is touched standing out. */
@Composable
private fun FormatMarks(book: BookView) {
    FlowRow(
        Modifier.padding(Space.xs).testTag("book-formats-${book.uid}"),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        book.formats.forEach { format ->
            val opens = format == book.format && format in BookFormats.READABLE
            val scheme = MaterialTheme.colorScheme
            Pill(
                format.uppercase(),
                if (opens) scheme.primary else scheme.onSurfaceVariant,
                Modifier.background(scheme.surface, CircleShape)
                    .testTag(if (opens) "book-format-open-${book.uid}" else "book-format-$format-${book.uid}"),
            )
        }
    }
}

@Composable
private fun BookState(book: BookView) {
    val palette = LocalPalette.current
    val label = bookStatusLabel(book.status)
    if (label == null) {
        if (book.read) Pill(FINISHED_LABEL, palette.success)
        return
    }
    val color = when (book.status) {
        BookStatus.NEW -> palette.info
        BookStatus.LOCKED, BookStatus.UNSUPPORTED -> palette.warning
        else -> palette.danger
    }
    Pill(label, color, Modifier.testTag("book-status-${book.uid}"))
}

/** One entry for each format of the book the app reads, when there is more than one. */
private fun openAsActions(book: BookView, readable: Boolean, actions: BookActions): List<MenuAction> =
    book.formats.filter { it in BookFormats.READABLE }.takeIf { it.size > 1 }.orEmpty().map { format ->
        MenuAction("Abrir como ${format.uppercase()}", "book-as-$format-${book.uid}", readable) {
            actions.openAs(format)
        }
    }

private fun menuOf(book: BookView, readable: Boolean, fixed: Boolean, canWrite: Boolean, actions: BookActions) =
    listOfNotNull(
        MenuAction("Abrir", "book-open-${book.uid}", readable, run = actions.open),
        MenuAction("Abrir em nova janela", "book-window-${book.uid}", readable, run = actions.openWindow)
            .takeUnless { fixed },
        *openAsActions(book, readable, actions).toTypedArray(),
        MenuAction(readMarkLabel(book.read), "book-read-${book.uid}", canWrite, run = actions.toggleRead),
        MenuAction("Detalhes", "book-details-${book.uid}", run = actions.details),
        MenuAction("Renomear", "book-rename-${book.uid}", canWrite, run = actions.rename),
        MenuAction(
            "Voltar ao nome original",
            "book-restore-${book.uid}",
            canWrite && book.renamed,
            run = actions.restoreName,
        ),
        MenuAction(
            if (book.hidden) "Mostrar na biblioteca" else "Ocultar da biblioteca",
            "book-hide-${book.uid}",
            canWrite,
            run = actions.toggleHidden,
        ),
        MenuAction("Cancelar pedido", "book-unask-${book.uid}", canWrite, run = actions.cancel)
            .takeIf { book.wished },
        MenuAction("Remover deste aparelho…", "book-drop-${book.uid}", canWrite, run = actions.removeCopy)
            .takeIf { book.managed },
        MenuAction(
            "Zerar progresso…",
            "book-reset-${book.uid}",
            canWrite && (book.page != null || book.percent != null),
            run = actions.reset,
        ),
        MenuAction(
            "Remover do catálogo…",
            "book-remove-${book.uid}",
            canWrite,
            destructive = true,
            run = actions.remove,
        ),
    )
