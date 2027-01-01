/*
 * Filename: acervo/MemoryAcervo.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.planning.MemoryPlanning
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.AcervoStore
import com.luk3rr.mind.core.store.AcervoWriter
import com.luk3rr.mind.core.store.BookCopyRow
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookFormatRow
import com.luk3rr.mind.core.store.BookPositionRow
import com.luk3rr.mind.core.store.BookRow
import com.luk3rr.mind.core.store.BookStateRow
import com.luk3rr.mind.core.store.InkRow
import com.luk3rr.mind.core.store.StoreFactory

internal const val ACERVO_MIGRATION = "a0"

/** A data folder whose catalog database is kept in memory; a write that fails leaves it as it was. */
internal class MemoryAcervo(val planning: MemoryPlanning = MemoryPlanning()) : StoreFactory by planning {
    var rows: AcervoRows? = null
    var applied = listOf(ACERVO_MIGRATION)
    var failWrites = false
    var migrated = 0
    val copies = mutableListOf<String>()

    override suspend fun acervoExists(dataDir: String) = rows != null

    override suspend fun createAcervo(dataDir: String, appliedAt: String) {
        rows = AcervoRows(device = "this-device")
    }

    override suspend fun migrateAcervo(dataDir: String, appliedAt: String) {
        migrated += 1
        applied = listOf(ACERVO_MIGRATION)
    }

    override suspend fun keepAcervoCopy(dataDir: String, why: String) {
        copies += why
    }

    override suspend fun openAcervo(dataDir: String, writable: Boolean): AcervoStore = Store(writable)

    /** The pages counted as read: book, study day and pages. */
    val pagesRead = mutableListOf<Triple<String, String, IntRange>>()

    private inner class Store(private val writable: Boolean) : AcervoStore {
        override suspend fun appliedMigrations() = applied

        override suspend fun rows() = checkNotNull(this@MemoryAcervo.rows)

        override suspend fun <T> write(nowMs: Long, block: AcervoWriter.() -> T): T {
            check(writable) { "read only" }
            val saved = this@MemoryAcervo.rows
            return try {
                Writer().block().also { check(!failWrites) { "the disk is full" } }
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                this@MemoryAcervo.rows = saved
                throw error
            }
        }

        override fun close() = Unit
    }

    private inner class Writer : AcervoWriter {
        override fun rows() = checkNotNull(this@MemoryAcervo.rows)

        private fun change(edit: AcervoRows.() -> AcervoRows) {
            this@MemoryAcervo.rows = rows().edit()
        }

        private fun edit(uid: String, edit: BookRow.() -> BookRow) = change {
            copy(books = books.map { if (it.uid == uid) it.edit() else it })
        }

        override fun insertBook(book: BookRow) = change { copy(books = books + book) }

        override fun saveInk(bookUid: String, rows: List<InkRow>) = error("the catalog tests draw nothing")

        override fun addPages(bookUid: String, day: String, pages: IntRange) {
            pagesRead += Triple(bookUid, day, pages)
        }

        override fun insertSession(uid: String, bookUid: String, startedAt: String, day: String): Long =
            error("the catalog tests count no time")

        override fun updateSession(id: Long, endedAt: String, seconds: Int) = error("the catalog tests count no time")

        override fun deleteSession(id: Long, deletedAt: String) = error("the catalog tests count no time")

        override fun updateBook(uid: String, relPath: String, title: String, contentHash: String?) =
            edit(uid) { copy(relPath = relPath, title = title, contentHash = contentHash) }

        override fun saveOpening(uid: String, format: String) = edit(uid) { copy(format = format) }

        override fun saveFormat(format: BookFormatRow) = change {
            copy(formats = formats.filterNot { it.bookUid == format.bookUid && it.format == format.format } + format)
        }

        override fun savePosition(position: BookPositionRow) = change {
            copy(
                positions = positions.filterNot {
                    it.bookUid == position.bookUid && it.format == position.format
                } + position,
            )
        }

        override fun deleteBook(uid: String, deletedAt: String) = change {
            copy(
                books = books.map { if (it.uid == uid) it.copy(deleted = true) else it },
                files = files.filterNot { it.bookUid == uid },
                states = states.map { if (it.bookUid == uid) BookStateRow(uid, 1, null, null, null) else it },
            )
        }

        override fun reviveBook(uid: String, relPath: String, title: String, contentHash: String?) =
            edit(uid) { copy(deleted = false, relPath = relPath, title = title, contentHash = contentHash) }

        override fun renameBook(uid: String, customTitle: String?) = edit(uid) { copy(customTitle = customTitle) }

        override fun hideBook(uid: String, hidden: Boolean) = edit(uid) { copy(hidden = hidden) }

        override fun saveAuthor(uid: String, author: String) = edit(uid) { copy(author = author) }

        override fun saveState(state: BookStateRow) = change {
            copy(states = states.filterNot { it.bookUid == state.bookUid } + state)
        }

        override fun saveRead(uid: String, read: Boolean) = change { copy(read = this.read + (uid to read)) }

        override fun saveFile(file: BookFileRow) = change {
            copy(files = files.filterNot { it.bookUid == file.bookUid && it.format == file.format } + file)
        }

        override fun removeFile(uid: String, format: String?) = change {
            copy(files = files.filterNot { it.bookUid == uid && (format == null || it.format == format) })
        }

        override fun describeBook(uid: String, size: Long?, pages: Int?, coverHash: String?, coverExt: String?) =
            edit(uid) { copy(size = size, pages = pages, coverHash = coverHash, coverExt = coverExt) }

        override fun saveCopy(copy: BookCopyRow) = change {
            copy(
                copies = copies.filterNot {
                    it.bookUid == copy.bookUid && it.device == copy.device && it.format == copy.format
                } + copy,
            )
        }

        override fun saveWish(uid: String, askedAt: String?, format: String?) = change {
            val named = if (askedAt == null || format == null) wishedFormats - uid else wishedFormats + (uid to format)
            copy(wishes = if (askedAt == null) wishes - uid else wishes + uid, wishedFormats = named)
        }

        override fun device() = rows().device
    }
}
