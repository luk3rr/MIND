/*
 * Filename: PdfOutline.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.OutlineEntry
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import java.io.IOException

/** A broken file can make its outline loop; these bounds end the reading. */
private const val MOST_ENTRIES = 2000
private const val DEEPEST = 6

/** The page an entry points at, from 1, or `null` when it points nowhere that can be found. */
private fun pageOf(document: PDDocument, item: PDOutlineItem): Int? = try {
    item.findDestinationPage(document)?.let { document.pages.indexOf(it) + 1 }?.takeIf { it > 0 }
} catch (_: IOException) {
    null
}

private fun collect(document: PDDocument, node: PDOutlineNode, level: Int, into: MutableList<OutlineEntry>) {
    var item = node.firstChild
    var seen = 0
    while (item != null && into.size < MOST_ENTRIES && seen < MOST_ENTRIES) {
        val title = item.title?.trim().orEmpty()
        pageOf(document, item)?.let { into += OutlineEntry(title, it, level) }
        if (level < DEEPEST) collect(document, item, level + 1, into)
        item = item.nextSibling
        seen += 1
    }
}

/** The outline (bookmarks) of a document, flattened in reading order. */
internal fun outlineOf(document: PDDocument): List<OutlineEntry> {
    val root = document.documentCatalog.documentOutline ?: return emptyList()
    return mutableListOf<OutlineEntry>().also { collect(document, root, 0, it) }
}
