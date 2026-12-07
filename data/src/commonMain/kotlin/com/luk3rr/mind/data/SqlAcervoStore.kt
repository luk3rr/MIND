/*
 * Filename: SqlAcervoStore.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.AcervoStore
import com.luk3rr.mind.core.store.AcervoWriter
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookRow
import com.luk3rr.mind.core.store.BookStateRow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What `acervo.db` holds. */
internal fun SqlDriver.acervoRows(): AcervoRows {
    val books = rows(
        "SELECT uid, rel_path, format, title, content_hash, created_at, deleted_at, custom_title, hidden, author " +
            "FROM book ORDER BY uid",
    ) {
        with(Columns(it)) {
            BookRow(
                uid = checkNotNull(text()),
                relPath = checkNotNull(text()),
                format = checkNotNull(text()),
                title = checkNotNull(text()),
                contentHash = text(),
                createdAt = checkNotNull(text()),
                deleted = text() != null,
                customTitle = text(),
                hidden = int() == 1,
                author = text(),
            )
        }
    }
    val states = rows("SELECT book_uid, page, zoom, continuous, opened_at FROM book_state ORDER BY book_uid") {
        with(Columns(it)) {
            BookStateRow(checkNotNull(text()), checkNotNull(int()), real(), int()?.let { flag -> flag != 0 }, text())
        }
    }
    val files = rows(
        "SELECT book_uid, size, modified_ms, status, pages, cover_name, title_source, seen_at " +
            "FROM book_file ORDER BY book_uid",
    ) {
        with(Columns(it)) {
            BookFileRow(
                bookUid = checkNotNull(text()),
                size = checkNotNull(long()),
                modifiedMs = checkNotNull(long()),
                status = checkNotNull(text()),
                pages = int(),
                coverName = text(),
                titleSource = checkNotNull(text()),
                seenAt = checkNotNull(text()),
            )
        }
    }
    return AcervoRows(books, states, files)
}

/**
 * `acervo.db` over one connection. Rows that travel are only inserted and updated: the database refuses to remove
 * them, and its triggers note every change.
 */
internal class SqlAcervoStore(private val driver: SqlDriver, private val writer: ChangeWriter? = null) : AcervoStore {
    private val lock = Mutex()
    private val transacter = object : TransacterImpl(driver) {}

    override suspend fun appliedMigrations(): List<String> = driver.appliedMigrationIds()

    override suspend fun rows(): AcervoRows = lock.withLock { driver.acervoRows() }

    override suspend fun <T> write(nowMs: Long, block: AcervoWriter.() -> T): T = lock.withLock {
        transacter.transactionWithResult {
            driver.run("UPDATE writer SET now_ms = ?", listOf(nowMs))
            writer?.let { driver.run("UPDATE writer SET device = ?", listOf(it.device)) }
            SqlAcervoWriter(driver).block()
        }
    }

    override fun close() = driver.close()
}

private class SqlAcervoWriter(private val driver: SqlDriver) : AcervoWriter {
    override fun rows() = driver.acervoRows()

    override fun insertBook(book: BookRow) {
        driver.run(
            "INSERT INTO book (uid, rel_path, format, title, content_hash, created_at) VALUES (?, ?, ?, ?, ?, ?)",
            listOf(book.uid, book.relPath, book.format, book.title, book.contentHash, book.createdAt),
        )
    }

    override fun updateBook(uid: String, relPath: String, title: String, contentHash: String?) {
        driver.run(
            "UPDATE book SET rel_path = ?, title = ?, content_hash = ? WHERE uid = ?",
            listOf(relPath, title, contentHash, uid),
        )
    }

    override fun deleteBook(uid: String, deletedAt: String) {
        driver.run("UPDATE book SET deleted_at = ? WHERE uid = ?", listOf(deletedAt, uid))
        driver.run("DELETE FROM book_file WHERE book_uid = ?", listOf(uid))
        driver.run(
            "UPDATE book_state SET page = 1, zoom = NULL, continuous = NULL, opened_at = NULL WHERE book_uid = ?",
            listOf(uid),
        )
    }

    override fun reviveBook(uid: String, relPath: String, title: String, contentHash: String?) {
        driver.run(
            "UPDATE book SET deleted_at = NULL, rel_path = ?, title = ?, content_hash = ? WHERE uid = ?",
            listOf(relPath, title, contentHash, uid),
        )
    }

    override fun renameBook(uid: String, customTitle: String?) {
        driver.run("UPDATE book SET custom_title = ? WHERE uid = ?", listOf(customTitle, uid))
    }

    override fun hideBook(uid: String, hidden: Boolean) {
        driver.run("UPDATE book SET hidden = ? WHERE uid = ?", listOf(if (hidden) 1 else 0, uid))
    }

    override fun saveAuthor(uid: String, author: String) {
        driver.run("UPDATE book SET author = ? WHERE uid = ?", listOf(author, uid))
    }

    override fun saveState(state: BookStateRow) {
        driver.run(
            "INSERT INTO book_state (book_uid, page, zoom, continuous, opened_at) VALUES (?, ?, ?, ?, ?) " +
                "ON CONFLICT (book_uid) DO UPDATE SET page = excluded.page, zoom = excluded.zoom, " +
                "continuous = excluded.continuous, opened_at = excluded.opened_at",
            listOf(state.bookUid, state.page, state.zoom, state.continuous?.let { if (it) 1 else 0 }, state.openedAt),
        )
    }

    override fun saveFile(file: BookFileRow) {
        driver.run(
            "INSERT OR REPLACE INTO book_file " +
                "(book_uid, size, modified_ms, status, pages, cover_name, title_source, seen_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            listOf(
                file.bookUid,
                file.size,
                file.modifiedMs,
                file.status,
                file.pages,
                file.coverName,
                file.titleSource,
                file.seenAt,
            ),
        )
    }
}
