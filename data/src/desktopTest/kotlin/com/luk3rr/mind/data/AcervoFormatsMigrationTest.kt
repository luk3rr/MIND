/*
 * Filename: AcervoFormatsMigrationTest.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

private const val AT = "2026-12-31T10:00:00.000Z"
private const val BOOKS = 400

/** The format of a file after the conversion; `pdf` for a book with none, as the old catalog is read. */
private const val NEW_FORMAT = "CASE WHEN f.format IS NULL THEN 'pdf' ELSE f.format END"

/** The conversion of a catalog of one file for each book into one of formats, over a large fictitious catalog. */
class AcervoFormatsMigrationTest {
    private val root = scratchFolder("mind-acervo-formats")
    private val path get() = File(root, "acervo.db").absolutePath
    private val before = GeneratedMigrations.acervo.take(5)

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun SqlDriver.texts(sql: String): List<String> = rows(sql) { cursor ->
        val count = sql.substringAfter("SELECT ").substringBefore(" FROM").split(',').size
        with(Columns(cursor)) { List(count) { text() ?: "∅" }.joinToString("|") }
    }

    /** What a book says of itself and of its file, however the database keeps it. */
    private fun SqlDriver.books(format: String): List<String> = texts(
        "SELECT b.uid, b.title, b.custom_title, b.hidden, b.pages, b.cover_hash, s.page, s.opened_at, r.read, " +
            "$format, f.rel_path, f.status, f.hash, f.pages, f.cover_name, f.managed, c.device " +
            "FROM book b LEFT JOIN book_state s ON s.book_uid = b.uid LEFT JOIN book_read r ON r.book_uid = b.uid " +
            "LEFT JOIN book_file f ON f.book_uid = b.uid LEFT JOIN book_copy c ON c.book_uid = b.uid ORDER BY b.uid",
    )

    private fun oldCatalog() {
        File(path).createNewFile()
        migrateDatabase(path, before, AT)
        writableDriver(path).use { driver ->
            repeat(BOOKS) {
                val uid = "b${it.toString().padStart(4, '0')}"
                driver.run(
                    "INSERT INTO book (uid, rel_path, format, title, content_hash, created_at, deleted_at, size, " +
                        "pages, hidden) VALUES (?, ?, 'pdf', ?, ?, ?, ?, ?, 9, ?)",
                    listOf(
                        uid,
                        "Author $it/Title/$uid.pdf",
                        "Title $it",
                        "hash-$it",
                        AT,
                        AT.takeIf { _ -> it % 50 == 0 },
                        100 + it,
                        if (it % 7 == 0) 1 else 0,
                    ),
                )
                driver.run(
                    "INSERT INTO book_state (book_uid, page, opened_at) VALUES (?, ?, ?)",
                    listOf(uid, it % 9, AT),
                )
                if (it % 3 == 0) driver.run("INSERT INTO book_read (book_uid, read) VALUES (?, 1)", listOf(uid))
                if (it % 50 != 0) {
                    driver.run(
                        "INSERT INTO book_file (book_uid, size, modified_ms, status, pages, title_source, seen_at, " +
                            "rel_path, hash, managed) VALUES (?, ?, 5, 'ok', 9, 'file', ?, ?, ?, ?)",
                        listOf(uid, 100 + it, AT, "Author $it/Title/$uid.pdf", "hash-$it", it % 2),
                    )
                    driver.run(
                        "INSERT INTO book_copy (uid, book_uid, device, device_name, created_at) " +
                            "VALUES (?, ?, 'pc', 'PC', ?)",
                        listOf("$uid:pc", uid, AT),
                    )
                }
            }
        }
    }

    @Test
    fun everyBookReadsAsItDidAndBecomesAPdfFormat() = runBlocking {
        oldCatalog()
        val old = readOnlyDriver(path).use { it.books("'pdf'") }
        val started = System.nanoTime()
        BundledStoreFactory().migrateAcervo(root.absolutePath, AT)
        println("catalog of $BOOKS books converted in ${(System.nanoTime() - started) / 1_000_000} ms")
        readOnlyDriver(path).use { driver ->
            assertEquals(old, driver.books(NEW_FORMAT))
            val live = BOOKS - BOOKS / 50
            assertEquals(
                listOf("$live|$live"),
                driver.texts(
                    "SELECT count(*), count(c.uid) FROM book_format f JOIN book b ON b.uid = f.book_uid " +
                        "AND b.size = f.size AND b.content_hash = f.content_hash JOIN change c ON " +
                        "c.entity = 'book_format' AND c.uid = f.uid AND c.stamp = 0 AND c.device = ''",
                ),
            )
            assertEquals(
                listOf("b0001:pdf|b0001.pdf"),
                driver.texts("SELECT uid, file_name FROM book_format WHERE uid = 'b0001:pdf'"),
            )
        }
        val rows = BundledStoreFactory().openAcervo(root.absolutePath, writable = false).use { it.rows() }
        assertEquals(BOOKS, rows.books.size)
        assertEquals(BOOKS - BOOKS / 50, rows.formats.size)
        assertNull(rows.formats.firstOrNull { it.format != "pdf" })
    }

    @Test
    fun aConversionThatStopsInTheMiddleChangesNothingAndCanBeMadeAgain() = runBlocking {
        oldCatalog()
        val old = readOnlyDriver(path).use { it.books("'pdf'") }
        val last = GeneratedMigrations.acervo.last()
        val broken = before + Migration(last.id, "${last.sql}\n--> statement-breakpoint\nSELECT * FROM no_such_table")
        assertFailsWith<Exception> { migrateDatabase(path, broken, AT) }
        readOnlyDriver(path).use { driver ->
            assertEquals(old, driver.books("'pdf'"))
            assertEquals(emptyList(), driver.texts("SELECT name FROM sqlite_master WHERE name = 'book_format'"))
        }
        BundledStoreFactory().migrateAcervo(root.absolutePath, AT)
        assertEquals(old, readOnlyDriver(path).use { it.books(NEW_FORMAT) })
    }
}
