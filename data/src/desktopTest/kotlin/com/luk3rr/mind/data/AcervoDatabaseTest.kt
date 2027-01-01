/*
 * Filename: AcervoDatabaseTest.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookRow
import com.luk3rr.mind.core.store.BookStateRow
import com.luk3rr.mind.data.exchange.ACERVO_RULES
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val AT = "2026-12-07T10:00:00.000Z"

/** What travels to other devices and what is a fact about the files of this one, for every column of `acervo.db`. */
private val CLASSIFIED = mapOf(
    "book" to (
        "uid, rel_path, format, title, content_hash, created_at, deleted_at, custom_title, hidden, author, size, " +
            "pages, cover_hash, cover_ext" to "travels"
        ),
    "book_state" to ("book_uid, page, zoom, continuous, opened_at" to "travels"),
    "book_copy" to ("uid, book_uid, device, device_name, created_at, deleted_at, format" to "travels"),
    "book_format" to ("uid, book_uid, format, size, content_hash, file_name, deleted_at" to "travels"),
    "book_position" to ("uid, book_uid, format, chapter, char_offset, fraction" to "travels"),
    "book_ink" to ("uid, book_uid, page, data, created_at, deleted_at" to "travels"),
    "book_session" to ("uid, book_uid, started_at, ended_at, seconds, day, deleted_at" to "travels"),
    "book_progress" to ("uid, book_uid, day, ranges" to "travels"),
    "book_file" to (
        "book_uid, format, size, modified_ms, status, pages, cover_name, title_source, seen_at, rel_path, hash, " +
            "managed" to "local"
        ),
    "book_wish" to ("book_uid, asked_at, format" to "local"),
    "change" to ("entity, uid, seq, stamp, device" to "log"),
    "book_read" to ("book_uid, read" to "travels"),
    "writer" to ("id, device, now_ms, last_stamp, last_seq" to "local"),
    "sync_log" to ("id, log_id, owner, born_log, born_seq" to "log"),
    "sync_peer" to ("log_id, received, seen" to "log"),
    "sync_discarded" to ("id, entity, uid, values_json, stamp, device, replaced_at" to "log"),
)

private val BOOK = BookRow("b1", "autores/livro.pdf", "pdf", "Um livro", null, AT, deleted = false)

/** `acervo.db` made by its migration, in a folder of its own that is removed after each test. */
@Suppress("TooManyFunctions") // one test per behaviour
class AcervoDatabaseTest {
    private val root = scratchFolder("mind-acervo")
    private val factory = BundledStoreFactory()
    private val dir = root.absolutePath

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun texts(sql: String): List<String> = readOnlyDriver(File(root, "acervo.db").absolutePath).use { driver ->
        driver.rows(sql) { cursor ->
            val count = sql.substringAfter("SELECT ").substringBefore(" FROM").split(',').size
            with(Columns(cursor)) { List(count) { text() ?: "∅" }.joinToString("|") }
        }
    }

    private suspend fun create() = factory.createAcervo(dir, AT)

    @Test
    fun theDatabaseIsMadeByItsMigrationAndNothingElse() = runBlocking {
        assertFalse(factory.acervoExists(dir))
        create()
        assertTrue(factory.acervoExists(dir))
        assertEquals(
            listOf(
                "0000_init.sql",
                "0001_book_extras.sql",
                "0002_sync.sql",
                "0003_ink.sql",
                "0004_book_read.sql",
                "0005_book_formats.sql",
                "0006_book_sessions.sql",
                "0007_page_progress.sql",
            ),
            factory.openAcervo(dir, writable = false).use { it.appliedMigrations() },
        )
        assertFalse(File(root, "acervo.db.new").exists())
    }

    @Test
    fun everyColumnIsClassifiedAsTravellingOrLocal() = runBlocking {
        create()
        val travelling = CLASSIFIED.filterValues { it.second == "travels" }
        for (rules in ACERVO_RULES) {
            val key = if (rules.table in setOf("book_state", "book_read")) "book_uid" else "uid"
            val sent = listOf(key) + rules.columns.map { it.name }.filter { it != key }
            val columns = travelling.getValue(rules.table).first.split(", ")
            assertEquals(columns.sorted(), sent.sorted(), rules.table)
        }
        assertEquals(travelling.keys, ACERVO_RULES.map { it.table }.toSet())
        for ((table, classified) in CLASSIFIED) {
            val (columns, _) = classified
            val real = texts("SELECT name FROM pragma_table_info('$table') ORDER BY cid")
            assertEquals(columns.split(", "), real, table)
        }
        val tables = texts("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'")
        val known = CLASSIFIED.keys + "__migrations"
        assertTrue(tables.all { it in known || it.startsWith("_") }, "an unclassified table: $tables")
    }

    @Test
    fun aWriteIsReadBackAndNotedInTheLogOfChanges() = runBlocking {
        create()
        factory.openAcervo(dir, writable = true).use { store ->
            store.write(NOW) {
                insertBook(BOOK)
                saveState(BookStateRow("b1", 12, 1.5, true, AT))
                saveFile(BookFileRow("b1", 100, 5, "ok", 9, null, "file", AT))
            }
            val rows = store.rows()
            assertEquals(listOf(BOOK), rows.books)
            assertEquals(listOf(BookStateRow("b1", 12, 1.5, true, AT)), rows.states)
            assertEquals(listOf(BookFileRow("b1", 100, 5, "ok", 9, null, "file", AT)), rows.files)
        }
        assertEquals(listOf("book|b1", "book_state|b1"), texts("SELECT entity, uid FROM change ORDER BY entity"))
    }

    @Test
    fun aCatalogOfTheFirstVersionKeepsItsBooksAndProgressAndGainsTheNameHiddenAndAuthor() = runBlocking {
        val path = File(root, "acervo.db").absolutePath
        File(path).createNewFile()
        migrateDatabase(path, GeneratedMigrations.acervo.take(1), AT)
        writableDriver(path).use { driver ->
            driver.run(
                "INSERT INTO book (uid, rel_path, format, title, content_hash, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                listOf("b1", "autores/livro.pdf", "pdf", "Um livro", null, AT),
            )
            driver.run("INSERT INTO book_state (book_uid, page, opened_at) VALUES ('b1', 42, ?)", listOf(AT))
        }
        factory.migrateAcervo(dir, AT)
        factory.openAcervo(dir, writable = true).use { store ->
            assertEquals(8, store.appliedMigrations().size)
            assertEquals(BOOK, store.rows().books.single())
            assertEquals(42, store.rows().states.single().page)
            store.write(NOW) {
                renameBook("b1", "Meu nome")
                hideBook("b1", true)
                saveAuthor("b1", "Fulana de Tal")
            }
            assertEquals(
                BOOK.copy(customTitle = "Meu nome", hidden = true, author = "Fulana de Tal"),
                store.rows().books.single(),
            )
            store.write(NOW + 1) { renameBook("b1", null) }
            assertEquals(null, store.rows().books.single().customTitle)
        }
        assertEquals(
            listOf("book|b1", "book_format|b1:pdf", "book_state|b1"),
            texts("SELECT entity, uid FROM change ORDER BY entity"),
        )
    }

    @Test
    fun theFilesOfThisDeviceNeverEnterTheLogOfChanges() = runBlocking {
        create()
        factory.openAcervo(dir, writable = true).use { store ->
            store.write(NOW) { saveFile(BookFileRow("b1", 100, 5, "ok", 9, null, "file", AT)) }
        }
        assertEquals(emptyList(), texts("SELECT entity FROM change"))
    }

    @Test
    fun aBookIsMarkedAsDeletedNeverRemoved() = runBlocking {
        create()
        factory.openAcervo(dir, writable = true).use { store ->
            store.write(NOW) {
                insertBook(BOOK)
                saveState(BookStateRow("b1", 12, 1.5, true, AT))
                saveFile(BookFileRow("b1", 100, 5, "ok", 9, null, "file", AT))
            }
            store.write(NOW + 1) { deleteBook("b1", AT) }
            val rows = store.rows()
            assertTrue(rows.books.single().deleted)
            assertEquals(BookStateRow("b1", 1, null, null, null), rows.states.single())
            assertTrue(rows.files.isEmpty())
            store.write(NOW + 2) { reviveBook("b1", "novo/livro.pdf", "Outro", "hash") }
            assertEquals(
                BookRow("b1", "novo/livro.pdf", "pdf", "Outro", "hash", AT, deleted = false),
                store.rows().books.single(),
            )
        }
        val refused = assertFailsWith<Exception> {
            readOnlyDriver(File(root, "acervo.db").absolutePath).use { it.run("DELETE FROM book") }
        }
        assertTrue(refused.message.orEmpty().isNotEmpty())
        writableDriver(File(root, "acervo.db").absolutePath).use { driver ->
            val failure = assertFailsWith<Exception> { driver.run("DELETE FROM book") }
            assertTrue("never removed" in failure.message.orEmpty(), failure.message)
        }
    }

    @Test
    fun theStampsOfChangesGrowAndFollowTheClockOfTheWrite() = runBlocking {
        create()
        factory.openAcervo(dir, writable = true).use { store ->
            store.write(NOW) { insertBook(BOOK) }
            store.write(NOW) { saveState(BookStateRow("b1", 2, null, null, null)) }
        }
        val stamps = texts("SELECT stamp FROM change ORDER BY seq").map { it.toLong() }
        assertEquals(listOf(NOW, NOW + 1), stamps)
    }

    @Test
    fun whatThisDeviceKnewAboutItsFilesKeepsItsPathWhenTheCatalogStartsToTravel() = runBlocking {
        val path = File(root, "acervo.db").absolutePath
        File(path).createNewFile()
        migrateDatabase(path, GeneratedMigrations.acervo.take(2), AT)
        writableDriver(path).use { driver ->
            driver.run(
                "INSERT INTO book (uid, rel_path, format, title, created_at, hidden) VALUES (?, ?, ?, ?, ?, 1)",
                listOf("b1", "autores/livro.pdf", "pdf", "Um livro", AT),
            )
            driver.run("INSERT INTO book_state (book_uid, page, opened_at) VALUES ('b1', 42, ?)", listOf(AT))
            driver.run(
                "INSERT INTO book_file (book_uid, size, modified_ms, status, pages, cover_name, title_source, " +
                    "seen_at) VALUES ('b1', 100, 5, 'ok', 9, 'c.png', 'file', ?)",
                listOf(AT),
            )
        }
        factory.migrateAcervo(dir, AT)
        factory.openAcervo(dir, writable = false).use { store ->
            val rows = store.rows()
            assertEquals("autores/livro.pdf", rows.files.single().relPath)
            assertEquals(false, rows.files.single().managed)
            assertEquals(100L, rows.books.single().size)
            assertEquals(9, rows.books.single().pages)
            assertTrue(rows.books.single().hidden)
            assertEquals(42, rows.states.single().page)
        }
    }
}
