/*
 * Filename: BookCard.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.luk3rr.mind.core.acervo.BookStatus
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.sync.FileState
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.Space

private const val GONE_ALPHA = 0.55f
private const val COVER_RATIO = 0.7f

/** What a book that cannot be read as usual is called on its card, or `null` for one that can. */
internal fun bookStatusLabel(status: String): String? = when (status) {
    BookStatus.MISSING -> "Arquivo não encontrado"
    BookStatus.LOCKED -> "Protegido por senha"
    BookStatus.BROKEN -> "Não foi possível abrir"
    BookStatus.NEW -> "Lendo o livro…"
    else -> null
}

/** Where the person is in a book, in words. */
internal fun bookProgressLabel(book: BookView): String = when {
    book.pages == null -> if (book.page == null) "Não aberto" else "Página ${book.page}"
    book.page == null -> "${book.pages} páginas"
    book.finished -> "Terminado · ${book.pages} páginas"
    else -> "Página ${book.page} de ${book.pages}"
}

/** What can be done with a book of the card, behind the "Mais" button. */
internal class BookActions(
    val open: () -> Unit,
    val openWindow: () -> Unit,
    val details: () -> Unit,
    val rename: () -> Unit,
    val restoreName: () -> Unit,
    val toggleHidden: () -> Unit,
    val reset: () -> Unit,
    val remove: () -> Unit,
    val fetch: () -> Unit,
    val cancel: () -> Unit,
    val removeCopy: () -> Unit,
)

@Composable
internal fun BookCard(
    book: BookView,
    model: AcervoModel,
    canWrite: Boolean,
    actions: BookActions,
    transfer: FileState? = null,
    modifier: Modifier = Modifier,
) {
    val reachable = model.view?.folderAvailable != false
    val readable = book.here && reachable
    // A book of another device is not a problem: only one whose file should be here and cannot be read is faded.
    val dimmed = book.status == BookStatus.MISSING || (book.here && !reachable)
    // Touching a book that is elsewhere offers to fetch it.
    val fetchable = !book.here && !book.wished && book.elsewhere.isNotEmpty() && canWrite
    Card(modifier.alpha(if (dimmed) GONE_ALPHA else 1f).testTag("book-${book.uid}")) {
        Column(
            Modifier.clickable(
                enabled = readable || fetchable,
                role = Role.Button,
                onClick = if (readable) actions.open else actions.fetch,
            ).padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Cover(book, model)
            Text(
                book.title,
                Modifier.testTag("book-title-${book.uid}"),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (book.author.isNotEmpty()) Author(book)
            if (book.hidden) {
                Text(
                    "Oculto",
                    Modifier.testTag("book-hidden-${book.uid}"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            bookStatusLabel(book.status)?.let { label ->
                Text(
                    label,
                    Modifier.testTag("book-status-${book.uid}"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error.takeIf { book.status != BookStatus.NEW }
                        ?: MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                bookProgressLabel(book),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CopyState(book, model, transfer, actions.fetch)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.s), horizontalArrangement = Arrangement.End) {
            ActionMenu(menuOf(book, readable, model.fixed, canWrite, actions), "book-menu-${book.uid}")
        }
    }
}

private fun menuOf(book: BookView, readable: Boolean, fixed: Boolean, canWrite: Boolean, actions: BookActions) =
    listOfNotNull(
        MenuAction("Abrir", "book-open-${book.uid}", readable, run = actions.open),
        MenuAction("Abrir em janela", "book-window-${book.uid}", readable, run = actions.openWindow)
            .takeUnless { fixed },
        MenuAction("Detalhes", "book-details-${book.uid}", run = actions.details),
        MenuAction("Renomear…", "book-rename-${book.uid}", canWrite, run = actions.rename),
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
        MenuAction("Zerar progresso…", "book-reset-${book.uid}", canWrite && book.page != null, run = actions.reset),
        MenuAction(
            "Remover do catálogo…",
            "book-remove-${book.uid}",
            canWrite,
            destructive = true,
            run = actions.remove,
        ),
    )

@Composable
private fun Author(book: BookView) {
    Text(
        book.author,
        Modifier.testTag("book-author-${book.uid}"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The cover of a book, drawn in the background; a plain block with its first letter while there is none. */
@Composable
private fun Cover(book: BookView, model: AcervoModel) {
    val picture: ImageBitmap? by produceState<ImageBitmap?>(null, book.uid, book.coverReady, book.modifiedMs) {
        value = model.cover(book)
    }
    val shape = RoundedCornerShape(Corners.panel)
    Box(
        Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val shown = picture
        if (shown != null) {
            Image(
                shown,
                contentDescription = "Capa de ${book.title}",
                modifier = Modifier.fillMaxWidth().testTag("book-cover-${book.uid}"),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                book.title.firstOrNull()?.uppercase().orEmpty(),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
