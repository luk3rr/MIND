/*
 * Filename: acervo/CatalogRows.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.listing.NaturalOrder
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookFormatRow
import com.luk3rr.mind.core.store.BookRow
import kotlin.math.roundToInt

private const val HUNDRED = 100

/** Where the file of a book is on this device: the path kept for the device, else the one the book came with. */
internal fun pathOf(book: BookRow, file: BookFileRow?): String = file?.relPath?.ifEmpty { null } ?: book.relPath

/** The files and formats of each book, found once for every book of the catalog. */
internal class CatalogRows(val rows: AcervoRows) {
    private val files = rows.files.groupBy { it.bookUid }
    private val formats = rows.formats.groupBy { it.bookUid }
    private val positions = rows.positions.groupBy { it.bookUid }

    /** How far the person is into a flowing format, from 0 to 100; `null` for a format read in pages. */
    fun percentOf(uid: String, format: String?): Int? {
        val place = positions[uid]?.firstOrNull { it.format == format && it.format in BookFormats.FLOWING }
        return place?.fraction?.takeIf { it > 0 }?.let { (it * HUNDRED).roundToInt().coerceIn(0, HUNDRED) }
    }

    fun files(uid: String): List<BookFileRow> = files[uid].orEmpty()

    /** The files of a book that are on this device. */
    fun present(uid: String): List<BookFileRow> = files(uid).filter { it.status != BookStatus.MISSING }

    fun format(uid: String, format: String): BookFormatRow? = formats[uid]?.firstOrNull { it.format == format }

    /** The formats of a book that some device still has. */
    fun liveFormats(uid: String): List<BookFormatRow> = formats[uid].orEmpty().filter { it.deletedAt == null }

    /** Every format [book] has, here or elsewhere, the one that opens first. */
    fun formatNames(book: BookRow): List<String> = BookFormats.ordered(
        liveFormats(book.uid).map { it.format } + present(book.uid).map { it.format },
    ).ifEmpty { listOf(book.format) }

    /** Where each of the [names] formats of [book] is. */
    fun copiesOf(book: BookRow, names: List<String>): List<FormatCopy> = names.map { name ->
        val here = present(book.uid).firstOrNull { it.format == name }
        val holders = rows.copies
            .filter { it.bookUid == book.uid && it.format == name && !it.deleted && it.device != rows.device }
        FormatCopy(
            name,
            here?.size?.takeIf { it > 0 } ?: format(book.uid, name)?.size ?: book.size ?: 0,
            here = here != null,
            managed = here?.managed == true,
            elsewhere = holders.map { it.deviceName }.distinct().sortedWith(NaturalOrder),
        )
    }

    /** The file that stands for the book on this device: the one that opens, among those here if there is one. */
    fun primary(uid: String): BookFileRow? {
        val candidates = present(uid).ifEmpty { files(uid) }
        val opening = BookFormats.opening(candidates.map { it.format })
        return candidates.firstOrNull { it.format == opening }
    }
}
