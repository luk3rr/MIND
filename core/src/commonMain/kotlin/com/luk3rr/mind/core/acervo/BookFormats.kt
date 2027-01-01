/*
 * Filename: acervo/BookFormats.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

/** The formats of the files that are books, named by their extension. */
object BookFormats {
    const val PDF = "pdf"

    /** Every format, the one that opens first when a book has several coming first. */
    val ALL = listOf(PDF, "epub", "mobi", "azw", "azw3", "djvu", "fb2", "cbz", "cbr", "lit")

    const val EPUB = "epub"
    const val MOBI = "mobi"

    /** The formats whose text flows: their pages depend on the screen and the letter. */
    val FLOWING = setOf(EPUB, MOBI)

    /** The formats the app can open. */
    val READABLE = setOf(PDF) + FLOWING

    /** [formats] in the order of preference; a name that is not a format of a book goes last. */
    fun ordered(formats: Collection<String>): List<String> =
        formats.distinct().sortedBy { ALL.indexOf(it).takeIf { at -> at >= 0 } ?: ALL.size }

    /** The format a book with [formats] opens with: the first one the app reads, else the first of all. */
    fun opening(formats: Collection<String>): String? {
        val known = ordered(formats)
        return known.firstOrNull { it in READABLE } ?: known.firstOrNull()
    }
}

/** The format of the file at [relPath]. */
fun formatOf(relPath: String): String = extensionOf(relPath)
