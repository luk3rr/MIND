/*
 * Filename: ReadingProgress.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.luk3rr.mind.core.contract.MaterialView

/** What a PDF read to its end is called, in a line of text or in the pill of a card. */
internal const val FINISHED_LABEL = "Terminado"

internal fun isFinished(page: Int?, pages: Int?): Boolean = page != null && pages != null && page >= pages

/**
 * The line of progress of a card, short enough for one line. A finished PDF says so in a pill, so the line only has its
 * length; while the pill says something else ([pillTaken]), the line says that the last page was reached.
 */
internal fun cardProgressLabel(page: Int?, pages: Int?, pillTaken: Boolean): String = when {
    isFinished(page, pages) && !pillTaken -> readingProgressLabel(null, pages)
    page != null && pages != null -> "Pág. ${minOf(page, pages)} de $pages"
    else -> readingProgressLabel(page, pages)
}

/** Where the person is in a PDF of [pages] pages, stopped at [page], in words; the same for books and materials. */
internal fun readingProgressLabel(page: Int?, pages: Int?): String {
    val length = pages?.let { if (it == 1) "1 página" else "$it páginas" }
    return when {
        length == null -> if (page == null) "Não aberto" else "Página $page"
        page == null -> length
        isFinished(page, pages) -> "$FINISHED_LABEL · $length"
        else -> "Página $page de $pages"
    }
}

/** The short form of where the person is, for a line of a list; `null` while the PDF was never read. */
internal fun readingPlaceLabel(page: Int?, pages: Int?): String? =
    page?.let { "pág. $it" + pages?.let { total -> " de $total" }.orEmpty() }

/**
 * The progress of a material, as that of a book. `null` for what is not a PDF, which the reader of the app does not
 * open, and for a PDF still being imported, with neither pages nor a place to tell.
 */
internal fun materialProgressLabel(material: MaterialView): String? =
    if (material.kind == "pdf" && (material.pageCount != null || material.lastPage != null)) {
        readingProgressLabel(material.lastPage, material.pageCount)
    } else {
        null
    }

/** The line of progress on the card of a cover: always one line, so it never makes a card taller. */
@Composable
internal fun CoverProgress(label: String, modifier: Modifier = Modifier) {
    Text(
        label,
        modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
