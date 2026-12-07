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
)

/** Everything `acervo.db` holds. */
data class AcervoRows(
    val books: List<BookRow> = emptyList(),
    val states: List<BookStateRow> = emptyList(),
    val files: List<BookFileRow> = emptyList(),
)

/** The reads and writes a use case of the catalog makes inside one transaction. */
interface AcervoWriter {
    /** What the database holds, as this transaction sees it. */
    fun rows(): AcervoRows

    fun insertBook(book: BookRow)

    /** Changes what a book says about itself; the uid and the creation never change. */
    fun updateBook(uid: String, relPath: String, title: String, contentHash: String?)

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

    /** Writes what is known about the file of a book, replacing what was there. */
    fun saveFile(file: BookFileRow)
}

/** The book catalog database, `acervo.db`. */
interface AcervoStore : AutoCloseable {
    suspend fun appliedMigrations(): List<String>

    suspend fun rows(): AcervoRows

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
