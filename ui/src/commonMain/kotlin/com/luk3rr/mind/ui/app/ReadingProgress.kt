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
import com.luk3rr.mind.core.contract.MaterialView

/** Where the person is in a PDF of [pages] pages, stopped at [page], in words; the same for books and materials. */
internal fun readingProgressLabel(page: Int?, pages: Int?): String {
    val length = pages?.let { if (it == 1) "1 página" else "$it páginas" }
    return when {
        length == null -> if (page == null) "Não aberto" else "Página $page"
        page == null -> length
        page >= pages -> "Terminado · $length"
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

/** The line of progress on the card of a cover. */
@Composable
internal fun CoverProgress(label: String, modifier: Modifier = Modifier) {
    Text(
        label,
        modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
