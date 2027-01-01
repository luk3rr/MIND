/*
 * Filename: acervo/BookModels.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.contract.ReaderInfo
import com.luk3rr.mind.core.reader.TextPosition

/** What is known about the file of a book (`book_file.status`). */
object BookStatus {
    /** Found by the scan and not read yet: its name, cover and page count are still to be made. */
    const val NEW = "new"
    const val OK = "ok"

    /** The catalog has the book and this device never had its file. */
    const val REMOTE = "remote"

    /** The folder is there and the file is not. */
    const val MISSING = "missing"

    /** The PDF asks for a password. */
    const val LOCKED = "locked"

    /** The PDF cannot be read. */
    const val BROKEN = "broken"

    /** The book has its file here and no format of it can be opened by the app. Only a view says it. */
    const val UNSUPPORTED = "unsupported"
}

/** Where the name of a book came from, by priority: the Calibre file, the metadata of the PDF, the name of the file. */
object TitleSource {
    const val CALIBRE = "calibre"
    const val PDF = "pdf"
    const val FILE = "file"

    /** The person named the book. */
    const val CUSTOM = "custom"
}

/** A book file seen in the folder: where it is (relative, with `/`), its size and when it was last changed. */
data class FoundFile(val relPath: String, val size: Long, val modifiedMs: Long)

/**
 * What a walk of the folder found: the files of books of every format, and the folders (relative, with `/`, the folder
 * itself being empty) that have a `metadata.opf`, each of which holds one book.
 */
data class Listing(val files: List<FoundFile>, val bookFolders: Set<String> = emptySet())

/** One format of a book: where its file is and how big it is. */
data class FormatCopy(
    val format: String,
    val size: Long,
    val here: Boolean,
    /** Whether the app made the file here, so it can be removed from this device. */
    val managed: Boolean,
    /** The names of the other devices that have this format. */
    val elsewhere: List<String>,
)

/** A book as the screen shows it. */
data class BookView(
    val uid: String,
    val title: String,
    val relPath: String,
    val format: String,
    val status: String,
    val size: Long,
    val modifiedMs: Long,
    val pages: Int?,
    val coverReady: Boolean,
    val titleSource: String,
    /** The page the person is on, or `null` when the book was never opened. */
    val page: Int?,
    val openedAt: String?,
    /** Who wrote the book; empty when the files give no one. */
    val author: String = "",
    val hidden: Boolean = false,
    /** Whether [title] is a name the person gave. */
    val renamed: Boolean = false,
    /** Whether the file is on this device. */
    val here: Boolean = true,
    /** Whether the app made the file here (downloaded or added), so it can be removed from this device. */
    val managed: Boolean = false,
    /** The names of the other devices that have the file. */
    val elsewhere: List<String> = emptyList(),
    /** Whether this device asked for the file and does not have it yet. */
    val wished: Boolean = false,
    /** Whether the book was read: set on reaching its last page, or by hand. */
    val read: Boolean = false,
    /** The formats the book has, on any device, the one that opens first. */
    val formats: List<String> = listOf(BookFormats.PDF),
    /** How far into a flowing book the person is, from 0 to 100; `null` for one read in pages or never opened. */
    val percent: Int? = null,
    /** Each format the book has, in the order of [formats]. */
    val copies: List<FormatCopy> = emptyList(),
    /** The format asked for, when it was named; `null` for the one that opens. */
    val wishedFormat: String? = null,
)

/** The catalog, and whether it may be changed and whether its folder can be reached. */
data class CatalogView(val books: List<BookView>, val canWrite: Boolean, val folderAvailable: Boolean)

/** How far a scan is. */
data class ScanProgress(val phase: ScanPhase, val done: Int, val total: Int)

enum class ScanPhase { LISTING, COMPARING, READING }

/** What a scan did. [folderUnavailable] is set when nothing was changed because the folder could not be trusted. */
data class ScanReport(
    val books: Int,
    val added: List<String>,
    val changed: List<String>,
    val moved: List<String>,
    val missing: List<String>,
    val folderUnavailable: Boolean = false,
)

/** What the reader is given to open a book. */
data class OpenedBook(
    val uid: String,
    val path: String,
    val title: String,
    val page: Int,
    val zoom: Double?,
    val continuous: Boolean?,
    val format: String = BookFormats.PDF,
    /** Where the person was in a flowing book. */
    val position: TextPosition? = null,
)

/** What the screen shows about one book beyond its card. */
data class BookDetails(val view: BookView, val contentHash: String?, val titleFrom: String)

/** Where a book is and which state of its file this is; the reader draws pages from it. */
data class BookLocation(val path: String, val title: String, val version: String, val format: String = BookFormats.PDF)

/** What the reader of a book needs to start: the PDF, and how the person left the book. */
data class BookReaderInfo(
    val info: ReaderInfo,
    val zoom: Double?,
    val continuous: Boolean?,
    /** Whether the text flows: there are no pages until the book is arranged for a screen. */
    val flowing: Boolean = false,
)

/** A flowing book laid out for a screen: its pages and the one that shows where the person is. */
data class BookArrangement(val info: ReaderInfo, val page: Int)
