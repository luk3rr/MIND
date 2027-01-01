/*
 * Filename: SqlAcervoStore.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.reading.PageRanges
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.AcervoStore
import com.luk3rr.mind.core.store.AcervoWriter
import com.luk3rr.mind.core.store.BookCopyRow
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookFormatRow
import com.luk3rr.mind.core.store.BookPositionRow
import com.luk3rr.mind.core.store.BookProgressRow
import com.luk3rr.mind.core.store.BookRow
import com.luk3rr.mind.core.store.BookSessionRow
import com.luk3rr.mind.core.store.BookStateRow
import com.luk3rr.mind.core.store.InkRow
import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.ExchangingStore
import com.luk3rr.mind.data.exchange.ACERVO_RULES
import com.luk3rr.mind.data.exchange.RowExchange
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private fun SqlDriver.writerDevice(): String =
    rows("SELECT device FROM writer") { checkNotNull(Columns(it).text()) }.first()

private fun SqlDriver.bookRows(): List<BookRow> = rows(
    "SELECT uid, rel_path, format, title, content_hash, created_at, deleted_at, custom_title, hidden, author, " +
        "size, pages, cover_hash, cover_ext FROM book ORDER BY uid",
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
            size = long(),
            pages = int(),
            coverHash = text(),
            coverExt = text(),
        )
    }
}

private fun SqlDriver.stateRows(): List<BookStateRow> =
    rows("SELECT book_uid, page, zoom, continuous, opened_at FROM book_state ORDER BY book_uid") {
        with(Columns(it)) {
            BookStateRow(checkNotNull(text()), checkNotNull(int()), real(), int()?.let { flag -> flag != 0 }, text())
        }
    }

private fun SqlDriver.fileRows(): List<BookFileRow> = rows(
    "SELECT book_uid, size, modified_ms, status, pages, cover_name, title_source, seen_at, rel_path, hash, " +
        "managed, format FROM book_file ORDER BY book_uid, format",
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
            relPath = checkNotNull(text()),
            hash = text(),
            managed = int() == 1,
            format = checkNotNull(text()),
        )
    }
}

private fun SqlDriver.formatRows(): List<BookFormatRow> = rows(
    "SELECT book_uid, format, size, content_hash, file_name, deleted_at FROM book_format ORDER BY uid",
) {
    with(Columns(it)) {
        BookFormatRow(checkNotNull(text()), checkNotNull(text()), long(), text(), checkNotNull(text()), text())
    }
}

private fun SqlDriver.positionRows(): List<BookPositionRow> =
    rows("SELECT book_uid, format, chapter, char_offset, fraction FROM book_position ORDER BY uid") {
        with(Columns(it)) {
            BookPositionRow(
                checkNotNull(text()),
                checkNotNull(text()),
                checkNotNull(int()),
                checkNotNull(int()),
                checkNotNull(real()),
            )
        }
    }

private fun SqlDriver.copyRows(): List<BookCopyRow> =
    rows("SELECT book_uid, device, device_name, created_at, deleted_at, format FROM book_copy ORDER BY uid") {
        with(Columns(it)) {
            BookCopyRow(
                checkNotNull(text()),
                checkNotNull(text()),
                checkNotNull(text()),
                checkNotNull(text()),
                text() != null,
                checkNotNull(text()),
            )
        }
    }

private fun SqlDriver.readMarks(): Map<String, Boolean> =
    rows("SELECT book_uid, read FROM book_read") { with(Columns(it)) { checkNotNull(text()) to (int() == 1) } }.toMap()

/** The copies of the PDF keep the uid they had before a book had formats. */
private fun copyUid(copy: BookCopyRow): String {
    val base = "${copy.bookUid}:${copy.device}"
    return if (copy.format == "pdf") base else "$base:${copy.format}"
}

/** What `acervo.db` holds. */
internal fun SqlDriver.acervoRows(): AcervoRows {
    val asked = rows("SELECT book_uid, format FROM book_wish") {
        val columns = Columns(it)
        checkNotNull(columns.text()) to columns.text()
    }
    return AcervoRows(
        bookRows(),
        stateRows(),
        fileRows(),
        copyRows(),
        asked.map { it.first }.toSet(),
        asked.mapNotNull { (uid, format) -> format?.let { uid to it } }.toMap(),
        writerDevice(),
        readMarks(),
        formatRows(),
        positionRows(),
    )
}

private fun bookSessionRow(columns: Columns) = with(columns) {
    BookSessionRow(
        checkNotNull(long()),
        checkNotNull(text()),
        checkNotNull(text()),
        checkNotNull(text()),
        checkNotNull(text()),
        checkNotNull(int()),
        checkNotNull(text()),
    )
}

/**
 * `acervo.db` over one connection. Rows that travel are only inserted and updated: the database refuses to remove
 * them, and its triggers note every change.
 */
internal class SqlAcervoStore(
    private val driver: SqlDriver,
    /** Who and when the changes of this connection are; a read-only connection has none and cannot exchange. */
    private val writer: ChangeWriter? = null,
    /** Keeps a copy of the database before an exchange replaces something, under a name made from the time given. */
    private val keepCopy: (String) -> Unit = {},
    /** Told after each write that was committed. */
    private val onWritten: () -> Unit = {},
) : AcervoStore,
    ExchangingStore {
    private val lock = Mutex()
    private val transacter = object : TransacterImpl(driver) {}

    override suspend fun appliedMigrations(): List<String> = driver.appliedMigrationIds()

    override suspend fun rows(): AcervoRows = lock.withLock { driver.acervoRows() }

    override suspend fun sessions(firstDay: String): List<BookSessionRow> = lock.withLock {
        driver.rows(
            "SELECT s.rowid, s.book_uid, coalesce(b.custom_title, b.title, ''), s.started_at, s.ended_at, " +
                "s.seconds, s.day FROM book_session s LEFT JOIN book b ON b.uid = s.book_uid " +
                "WHERE s.deleted_at IS NULL AND s.day >= ? ORDER BY s.started_at DESC, s.rowid DESC",
            listOf(firstDay),
        ) { bookSessionRow(Columns(it)) }
    }

    override suspend fun readStamps(): Map<String, Long> = lock.withLock {
        driver.rows(
            "SELECT r.book_uid, c.stamp FROM book_read r JOIN change c ON c.entity = 'book_read' " +
                "AND c.uid = r.book_uid WHERE r.read = 1 AND c.stamp > 0",
        ) { with(Columns(it)) { checkNotNull(text()) to checkNotNull(long()) } }.toMap()
    }

    override suspend fun pageProgress(firstDay: String): List<BookProgressRow> = lock.withLock {
        driver.rows(
            "SELECT p.book_uid, coalesce(b.custom_title, b.title, ''), p.day, p.ranges FROM book_progress p " +
                "LEFT JOIN book b ON b.uid = p.book_uid WHERE p.day >= ? ORDER BY p.day, p.book_uid, p.uid",
            listOf(firstDay),
        ) {
            with(Columns(it)) {
                BookProgressRow(checkNotNull(text()), checkNotNull(text()), checkNotNull(text()), checkNotNull(text()))
            }
        }
    }

    override suspend fun ink(bookUid: String): List<InkRow> = lock.withLock {
        driver.rows(
            "SELECT uid, page, data, created_at, deleted_at FROM book_ink WHERE book_uid = ? ORDER BY created_at, uid",
            listOf(bookUid),
        ) { inkRow(Columns(it)) }
    }

    override suspend fun <T> write(nowMs: Long, block: AcervoWriter.() -> T): T = lock.withLock {
        transacter.transactionWithResult {
            driver.run("UPDATE writer SET now_ms = ?", listOf(nowMs))
            writer?.let { driver.run("UPDATE writer SET device = ?", listOf(it.device)) }
            SqlAcervoWriter(driver).block()
        }.also { onWritten() }
    }

    override suspend fun <T> exchanging(block: (ChangeLog) -> T): T = lock.withLock {
        val who = checkNotNull(writer) { "an exchange needs to know who writes" }
        block(RowExchange(driver, ACERVO_RULES, who, keepCopy))
    }

    override fun close() = driver.close()
}

@Suppress("TooManyFunctions") // one function per write of the port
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

    override fun saveOpening(uid: String, format: String) {
        driver.run("UPDATE book SET format = ? WHERE uid = ? AND format IS NOT ?", listOf(format, uid, format))
    }

    override fun saveFormat(format: BookFormatRow) {
        driver.run(
            "INSERT INTO book_format (uid, book_uid, format, size, content_hash, file_name, deleted_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (uid) DO UPDATE SET size = excluded.size, " +
                "content_hash = excluded.content_hash, file_name = excluded.file_name, " +
                "deleted_at = excluded.deleted_at WHERE size IS NOT excluded.size OR " +
                "content_hash IS NOT excluded.content_hash OR file_name IS NOT excluded.file_name OR " +
                "(deleted_at IS NULL) != (excluded.deleted_at IS NULL)",
            listOf(
                "${format.bookUid}:${format.format}",
                format.bookUid,
                format.format,
                format.size,
                format.contentHash,
                format.fileName,
                format.deletedAt,
            ),
        )
    }

    override fun savePosition(position: BookPositionRow) {
        driver.run(
            "INSERT INTO book_position (uid, book_uid, format, chapter, char_offset, fraction) " +
                "VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (uid) DO UPDATE SET chapter = excluded.chapter, " +
                "char_offset = excluded.char_offset, fraction = excluded.fraction",
            listOf(
                "${position.bookUid}:${position.format}",
                position.bookUid,
                position.format,
                position.chapter,
                position.offset,
                position.fraction,
            ),
        )
    }

    override fun deleteBook(uid: String, deletedAt: String) {
        driver.run("UPDATE book SET deleted_at = ? WHERE uid = ?", listOf(deletedAt, uid))
        driver.run("DELETE FROM book_file WHERE book_uid = ?", listOf(uid))
        driver.run(
            "UPDATE book_state SET page = 1, zoom = NULL, continuous = NULL, opened_at = NULL WHERE book_uid = ?",
            listOf(uid),
        )
        driver.run(
            "UPDATE book_position SET chapter = 0, char_offset = 0, fraction = 0 WHERE book_uid = ?",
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

    override fun saveRead(uid: String, read: Boolean) {
        // Only a change is written, so a mark that stayed the same does not travel again.
        driver.run(
            "INSERT INTO book_read (book_uid, read) VALUES (?, ?) " +
                "ON CONFLICT (book_uid) DO UPDATE SET read = excluded.read WHERE read IS NOT excluded.read",
            listOf(uid, if (read) 1 else 0),
        )
    }

    override fun saveFile(file: BookFileRow) {
        driver.run(
            "INSERT OR REPLACE INTO book_file " +
                "(book_uid, size, modified_ms, status, pages, cover_name, title_source, seen_at, rel_path, hash, " +
                "managed, format) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            listOf(
                file.bookUid,
                file.size,
                file.modifiedMs,
                file.status,
                file.pages,
                file.coverName,
                file.titleSource,
                file.seenAt,
                file.relPath,
                file.hash,
                if (file.managed) 1 else 0,
                file.format,
            ),
        )
    }

    override fun removeFile(uid: String, format: String?) {
        if (format == null) {
            driver.run("DELETE FROM book_file WHERE book_uid = ?", listOf(uid))
        } else {
            driver.run("DELETE FROM book_file WHERE book_uid = ? AND format = ?", listOf(uid, format))
        }
    }

    override fun describeBook(uid: String, size: Long?, pages: Int?, coverHash: String?, coverExt: String?) {
        // Only a change is written, so a book that stayed the same does not travel again.
        driver.run(
            "UPDATE book SET size = ?, pages = ?, cover_hash = ?, cover_ext = ? WHERE uid = ? AND " +
                "(size IS NOT ? OR pages IS NOT ? OR cover_hash IS NOT ? OR cover_ext IS NOT ?)",
            listOf(size, pages, coverHash, coverExt, uid, size, pages, coverHash, coverExt),
        )
    }

    override fun saveCopy(copy: BookCopyRow) {
        driver.run(
            "INSERT INTO book_copy (uid, book_uid, device, device_name, created_at, deleted_at, format) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (uid) DO UPDATE SET device_name = excluded.device_name, " +
                "deleted_at = excluded.deleted_at " +
                "WHERE device_name IS NOT excluded.device_name OR " +
                "(deleted_at IS NULL) != (excluded.deleted_at IS NULL)",
            listOf(
                copyUid(copy),
                copy.bookUid,
                copy.device,
                copy.deviceName,
                copy.createdAt,
                if (copy.deleted) copy.createdAt else null,
                copy.format,
            ),
        )
    }

    override fun saveWish(uid: String, askedAt: String?, format: String?) {
        if (askedAt == null) {
            driver.run("DELETE FROM book_wish WHERE book_uid = ?", listOf(uid))
        } else {
            driver.run(
                "INSERT OR REPLACE INTO book_wish (book_uid, asked_at, format) VALUES (?, ?, ?)",
                listOf(uid, askedAt, format),
            )
        }
    }

    override fun saveInk(bookUid: String, rows: List<InkRow>) {
        rows.forEach {
            driver.run(
                "INSERT INTO book_ink (uid, book_uid, page, data, created_at, deleted_at) VALUES (?, ?, ?, ?, ?, ?) " +
                    "ON CONFLICT (uid) DO UPDATE SET data = excluded.data, deleted_at = excluded.deleted_at",
                listOf(it.uid, bookUid, it.page, it.data, it.createdAt, it.deletedAt),
            )
        }
    }

    override fun insertSession(uid: String, bookUid: String, startedAt: String, day: String): Long {
        driver.run(
            "INSERT INTO book_session (uid, book_uid, started_at, ended_at, seconds, day) VALUES (?, ?, ?, ?, 0, ?)",
            listOf(uid, bookUid, startedAt, startedAt, day),
        )
        val ids = driver.rows("SELECT rowid FROM book_session WHERE uid = ?", listOf(uid)) { Columns(it).long() }
        return checkNotNull(ids.single())
    }

    override fun updateSession(id: Long, endedAt: String, seconds: Int) {
        driver.run("UPDATE book_session SET ended_at = ?, seconds = ? WHERE rowid = ?", listOf(endedAt, seconds, id))
    }

    override fun deleteSession(id: Long, deletedAt: String) {
        driver.run("UPDATE book_session SET deleted_at = ? WHERE rowid = ?", listOf(deletedAt, id))
    }

    override fun device(): String = driver.writerDevice()

    override fun addPages(bookUid: String, day: String, pages: IntRange) {
        val uid = "$bookUid:$day:${driver.writerDevice()}"
        val before = driver.rows("SELECT ranges FROM book_progress WHERE uid = ?", listOf(uid)) { Columns(it).text() }
            .firstOrNull()
        val after = (PageRanges.parse(before.orEmpty()) + pages).toString()
        if (after == before) return
        driver.run(
            "INSERT INTO book_progress (uid, book_uid, day, ranges) VALUES (?, ?, ?, ?) " +
                "ON CONFLICT (uid) DO UPDATE SET ranges = excluded.ranges",
            listOf(uid, bookUid, day, after),
        )
    }
}
