/*
 * Filename: acervo/CatalogWrites.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.AcervoWriter
import com.luk3rr.mind.core.store.BookCopyRow
import com.luk3rr.mind.core.store.BookFormatRow

/** The format a file of this device makes, when the catalog has none for it. */
internal fun formatOfFile(entry: Held) = BookFormatRow(
    entry.book.uid,
    entry.file.format,
    entry.file.size.takeIf { it > 0 },
    entry.file.hash,
    entry.path.substringAfterLast('/'),
)

/** A note to be written of whether this device has a format of a book. */
private data class Note(val uid: String, val format: String, val mine: Boolean)

/**
 * The writes that are missing for the catalog to say what this device has: its formats, what each book says of itself
 * and the notes of the files it has. There are none when it says it all, so nothing is written again. [covers] are the
 * pictures, as hash and extension, of the books that have no cover yet.
 */
internal class CatalogWrites(
    private val rows: AcervoRows,
    private val covers: Map<String, Pair<String, String>>,
    private val deviceName: String,
) {
    private val held = rows.held()

    fun pending(now: String): List<AcervoWriter.() -> Unit> = formats() + books() + openings() + notes(now)

    private fun formats(): List<AcervoWriter.() -> Unit> = held.mapNotNull { entry ->
        val format = entry.format
        val written = when {
            format == null -> formatOfFile(entry)

            // A file that is not the version of the format says nothing about it.
            entry.isOtherVersion() -> null

            format.size == null || (format.contentHash == null && entry.file.hash != null) -> format.copy(
                size = format.size ?: entry.file.size.takeIf { it > 0 },
                contentHash = format.contentHash ?: entry.file.hash,
            )

            else -> null
        }
        written?.takeIf { it != format }?.let { row -> { saveFormat(row) } }
    }

    /** What each book says of itself: its size, pages and cover. */
    private fun books(): List<AcervoWriter.() -> Unit> = held.groupBy { it.book.uid }.values.mapNotNull { entries ->
        val primary = entries.first()
        val book = primary.book
        val size = book.size ?: primary.file.size.takeIf { it > 0 }
        val pages = book.pages ?: entries.firstOrNull { it.file.format == BookFormats.PDF }?.file?.pages
        val coverHash = book.coverHash ?: covers[book.uid]?.first
        val coverExt = book.coverExt ?: covers[book.uid]?.second
        val same = size == book.size && pages == book.pages && coverHash == book.coverHash
        if (same || primary.isOtherVersion()) {
            null
        } else {
            { describeBook(book.uid, size, pages, coverHash, coverExt) }
        }
    }

    /** The format each book opens with, from every format any device has. */
    private fun openings(): List<AcervoWriter.() -> Unit> {
        val catalog = CatalogRows(rows)
        val here = held.groupBy({ it.book.uid }, { it.file.format })
        return rows.books.filter { !it.deleted }.mapNotNull { book ->
            val names = catalog.liveFormats(book.uid).map { it.format } + here[book.uid].orEmpty()
            val opening = BookFormats.opening(names)
            if (opening == null || opening == book.format) {
                null
            } else {
                { saveOpening(book.uid, opening) }
            }
        }
    }

    /** The notes of this device having a format that are wrong. */
    private fun notes(now: String): List<AcervoWriter.() -> Unit> {
        val here = held.map { it.book.uid to it.file.format }.toSet()
        val mine = rows.copies.filter { it.device == rows.device }.associateBy { it.bookUid to it.format }
        val live = rows.books.filter { !it.deleted }.map { it.uid }.toSet()
        val wrong = (here + mine.keys).filter { it.first in live }.mapNotNull { key ->
            val present = key in here
            val note = mine[key]?.takeIf { !it.deleted }
            // A note made before the device had a name is written again with it.
            val renamed = present && note != null && deviceName != UNNAMED && note.deviceName != deviceName
            Note(key.first, key.second, present).takeIf { present != (note != null) || renamed }
        }
        return wrong.map { note ->
            { saveCopy(BookCopyRow(note.uid, rows.device, deviceName, now, !note.mine, note.format)) }
        }
    }
}
