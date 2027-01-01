/*
 * Filename: store/AcervoStore.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** A book as it is stored, deleted ones included. `relPath` is relative to the folder of the catalog. */
data class BookRow(
    val uid: String,
    val relPath: String,
    val format: String,
    val title: String,
    val contentHash: String?,
    val createdAt: String,
    val deleted: Boolean,
    /** The name the person gave the book; `null` shows [title], the name the files give. */
    val customTitle: String? = null,
    val hidden: Boolean = false,
    /** Who wrote the book; `null` until the files were read for it, empty when they give no one. */
    val author: String? = null,
    /** The size of the file in bytes and its pages, so a device without it can show the book and ask for it. */
    val size: Long? = null,
    val pages: Int? = null,
    /** The SHA-256 and extension of the picture of the cover, which the other devices fetch. */
    val coverHash: String? = null,
    val coverExt: String? = null,
)

/** Where the person is in a book; a null [zoom] fits the page to the width, a null [continuous] follows the app. */
data class BookStateRow(
    val bookUid: String,
    val page: Int,
    val zoom: Double?,
    val continuous: Boolean?,
    val openedAt: String?,
)

/** What this device knows about the file of a book; it never travels to another device. */
data class BookFileRow(
    val bookUid: String,
    val size: Long,
    val modifiedMs: Long,
    val status: String,
    val pages: Int?,
    val coverName: String?,
    val titleSource: String,
    val seenAt: String,
    /** Where the file is under the folder of the books of this device, with `/`. */
    val relPath: String = "",
    /** The SHA-256 of the file as it was last read here, valid while [size] and [modifiedMs] stay. */
    val hash: String? = null,
    /** Whether the app made the file (downloaded or added): only such a file is ever deleted. */
    val managed: Boolean = false,
    /** The format of the file; a book has one file of each format on a device. */
    val format: String = "pdf",
)

/** One format a book has, wherever its file is; [deletedAt] once no device has it any more. */
data class BookFormatRow(
    val bookUid: String,
    val format: String,
    /** The size in bytes and the SHA-256 of the file; `null` until it was read. */
    val size: Long?,
    val contentHash: String?,
    /** The name to save a copy under. */
    val fileName: String,
    val deletedAt: String? = null,
)

/** Where the person is in a flowing format of a book, in a way that does not depend on the layout of the pages. */
data class BookPositionRow(
    val bookUid: String,
    val format: String,
    val chapter: Int,
    /** The characters of the chapter, spaces and hyphens apart, before the top of the page. */
    val offset: Int,
    /** How much of the book is behind, from 0 to 1. */
    val fraction: Double,
)

/** A device that has the file of a book; [deleted] once the file left it. */
data class BookCopyRow(
    val bookUid: String,
    val device: String,
    val deviceName: String,
    val createdAt: String,
    val deleted: Boolean = false,
    val format: String = "pdf",
)

/** One interval of reading a book of the catalog. [id] names it on this device only. */
data class BookSessionRow(
    val id: Long,
    val bookUid: String,
    val bookTitle: String,
    val startedAt: String,
    val endedAt: String,
    val seconds: Int,
    val day: String,
)

/** Everything `acervo.db` holds, apart from the drawings and the time of reading, which are read on their own. */
data class AcervoRows(
    val books: List<BookRow> = emptyList(),
    val states: List<BookStateRow> = emptyList(),
    val files: List<BookFileRow> = emptyList(),
    val copies: List<BookCopyRow> = emptyList(),
    /** The books this device asked for and does not have yet, by uid; local. */
    val wishes: Set<String> = emptySet(),
    /** The format named by a wish, by book; a wish without one is for the format that opens. */
    val wishedFormats: Map<String, String> = emptyMap(),
    /** Who this data folder writes as; empty while the database was never written. */
    val device: String = "",
    /** Whether each book was read, by uid; a book with no mark was not. */
    val read: Map<String, Boolean> = emptyMap(),
    /** The formats of the books, gone ones included. */
    val formats: List<BookFormatRow> = emptyList(),
    val positions: List<BookPositionRow> = emptyList(),
)

/** The reads and writes a use case of the catalog makes inside one transaction. */
@Suppress("TooManyFunctions") // one function per write of the catalog
interface AcervoWriter {
    /** What the database holds, as this transaction sees it. */
    fun rows(): AcervoRows

    fun insertBook(book: BookRow)

    /** Changes what a book says about itself; the uid and the creation never change. */
    fun updateBook(uid: String, relPath: String, title: String, contentHash: String?)

    /** Writes the format a book opens with. */
    fun saveOpening(uid: String, format: String)

    /** Writes one format of a book, replacing what was there; a row that stayed the same is not written. */
    fun saveFormat(format: BookFormatRow)

    /** Writes where the person is in a flowing format of a book. */
    fun savePosition(position: BookPositionRow)

    /** Marks a book as deleted, with its state. */
    fun deleteBook(uid: String, deletedAt: String)

    /** Gives a deleted book back, as it was found again by the scan, without the state it had. */
    fun reviveBook(uid: String, relPath: String, title: String, contentHash: String?)

    /** Gives a book the name the person chose; `null` goes back to the name the files give. */
    fun renameBook(uid: String, customTitle: String?)

    /** Keeps a book out of the catalog unless asked for, or brings it back. */
    fun hideBook(uid: String, hidden: Boolean)

    /** Writes who wrote a book, as the files say; empty when they give no one. */
    fun saveAuthor(uid: String, author: String)

    /** Writes where the person is in a book, replacing what was there. */
    fun saveState(state: BookStateRow)

    /** Marks a book as read, or as not read. */
    fun saveRead(uid: String, read: Boolean)

    /** Writes what is known about the file of a book, replacing what was there. */
    fun saveFile(file: BookFileRow)

    /** Forgets what is known about the files of a book on this device, or only about the one of [format]. */
    fun removeFile(uid: String, format: String? = null)

    /** Writes what the other devices need to show and fetch a book. */
    fun describeBook(uid: String, size: Long?, pages: Int?, coverHash: String?, coverExt: String?)

    /** Writes whether a device has the file of a book, replacing what was there for the two of them. */
    fun saveCopy(copy: BookCopyRow)

    /** Keeps that this device asked for a book, or forgets it with `null`. */
    fun saveWish(uid: String, askedAt: String?, format: String? = null)

    /** Writes drawings on a book as they are now; the creation of one that exists stays. */
    fun saveInk(bookUid: String, rows: List<InkRow>)

    /** Adds an interval of reading under the identifier [uid] and returns the id it has on this device. */
    fun insertSession(uid: String, bookUid: String, startedAt: String, day: String): Long

    /** Sets when an interval of reading ended and how many seconds it lasted. */
    fun updateSession(id: Long, endedAt: String, seconds: Int)

    /** Marks an interval of reading as deleted. */
    fun deleteSession(id: Long, deletedAt: String)

    /** Who this data folder writes as. */
    fun device(): String

    /** Adds [pages] to what this device read of a book on [day]. */
    fun addPages(bookUid: String, day: String, pages: IntRange) = Unit
}

/** The book catalog database, `acervo.db`. */
interface AcervoStore : AutoCloseable {
    suspend fun appliedMigrations(): List<String>

    suspend fun rows(): AcervoRows

    /** When each book marked as read was marked, in epoch milliseconds; unknown dates are left out. */
    suspend fun readStamps(): Map<String, Long> = emptyMap()

    /** What was read of each book from [firstDay] on, by day and book. */
    suspend fun pageProgress(firstDay: String = ""): List<BookProgressRow> = emptyList()

    /** The intervals of reading from [firstDay] on that were not deleted, the newest first. */
    suspend fun sessions(firstDay: String): List<BookSessionRow> = emptyList()

    /** The drawings on a book, erased ones included, the oldest first. */
    suspend fun ink(bookUid: String): List<InkRow> = emptyList()

    /**
     * Runs [block] in one transaction taken up front; anything it throws rolls the whole transaction back. [nowMs] is
     * the time noted for the changes. A store opened read-only refuses.
     */
    suspend fun <T> write(nowMs: Long, block: AcervoWriter.() -> T): T
}

/** What the book catalog needs from the files of a data folder. */
interface AcervoFiles {
    /** Whether `<dataDir>/acervo.db` exists. */
    suspend fun acervoExists(dataDir: String): Boolean = false

    /** Creates `<dataDir>/acervo.db` with every migration applied, recorded at [appliedAt]. */
    suspend fun createAcervo(dataDir: String, appliedAt: String): Unit = error("not available here")

    /** Opens `<dataDir>/acervo.db`, which must exist. */
    suspend fun openAcervo(dataDir: String, writable: Boolean): AcervoStore = error("not available here")

    /** Applies the migrations an `acervo.db` of an older version lacks, in place. */
    suspend fun migrateAcervo(dataDir: String, appliedAt: String): Unit = error("not available here")

    /** Keeps a copy of `acervo.db` as it is, named after [why]; throws when it cannot be made. */
    suspend fun keepAcervoCopy(dataDir: String, why: String): Unit = Unit
}
