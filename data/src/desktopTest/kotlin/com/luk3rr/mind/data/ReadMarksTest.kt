/*
 * Filename: ReadMarksTest.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.store.BookRow
import com.luk3rr.mind.data.exchange.Replica
import com.luk3rr.mind.data.exchange.idOf
import com.luk3rr.mind.data.exchange.settle
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val MATERIALS = "0018_material_read.sql"
private const val AT = "2026-03-10T15:00:00.000Z"

private fun material(title: String, kind: String, pages: Int?) =
    "INSERT INTO material (title, kind, filename, stored_path, status, page_count, created_at) VALUES " +
        "('$title', '$kind', 'a.pdf', 'files/$title/a.pdf', 'indexed', ${pages ?: "NULL"}, '$AT')"

private fun place(title: String, page: Int) =
    "INSERT INTO meta (key, value) SELECT 'reader.lastPage.' || uid, '$page' FROM material WHERE title = '$title'"

private const val MARKS =
    "SELECT m.title, p.value FROM meta p JOIN material m ON p.key = 'reader.read.' || m.uid ORDER BY m.title"

private const val MARK_VERSIONS = "SELECT stamp, device FROM change WHERE uid LIKE 'reader.read.%'"

/** The read marks: how the PDFs already at their end start, and how the marks travel. */
class ReadMarksTest {
    private val root = scratchFolder("mind-read-marks")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    @Test
    fun theMaterialsAlreadyAtTheirLastPageStartAsReadWithTheOldestVersion() {
        val database = File(root, "workspace.db")
        migrateFile(database, GeneratedMigrations.workspace.filter { it.id < MATERIALS })
        database.runSql(
            material("ended", "pdf", 5),
            material("half", "pdf", 5),
            material("never", "pdf", 5),
            material("unknown", "pdf", null),
            material("text", "text", 1),
            place("ended", 5),
            place("half", 4),
            place("unknown", 9),
            place("text", 1),
        )

        migrateFile(database)

        assertEquals(listOf("ended|1"), database.sqlTexts(MARKS))
        assertEquals(listOf("0|"), database.sqlTexts(MARK_VERSIONS))
        val seqs = database.sqlTexts("SELECT seq FROM change")
        assertEquals(seqs.size, seqs.toSet().size)
        assertEquals(seqs.maxOf { it.toLong() }.toString(), database.sqlTexts("SELECT last_seq FROM writer").single())
    }

    @Test
    fun theBooksAlreadyAtTheirLastPageStartAsRead() = runBlocking {
        val path = File(root, "acervo.db").absolutePath
        File(path).createNewFile()
        migrateDatabase(path, GeneratedMigrations.acervo.dropLast(1), AT)
        writableDriver(path).use { driver ->
            listOf("ended" to 9, "half" to 4).forEach { (uid, page) ->
                driver.run(
                    "INSERT INTO book (uid, rel_path, format, title, created_at, pages) VALUES (?, ?, ?, ?, ?, 9)",
                    listOf(uid, "$uid.pdf", "pdf", uid, AT),
                )
                driver.run(
                    "INSERT INTO book_state (book_uid, page, opened_at) VALUES (?, ?, ?)",
                    listOf(uid, page, AT),
                )
            }
        }
        val factory = BundledStoreFactory()

        factory.migrateAcervo(root.absolutePath, AT)

        factory.openAcervo(root.absolutePath, writable = true).use { store ->
            assertEquals(mapOf("ended" to true), store.rows().read)
            store.write(1) { saveRead("ended", false) }
            assertEquals(mapOf("ended" to false), store.rows().read)
            store.write(2) { insertBook(BookRow("new", "n.pdf", "pdf", "n", null, AT, deleted = false)) }
        }
    }

    @Test
    fun aMarkTravelsAndReadingElsewhereDoesNotTakeItAway() {
        val one = Replica(root, "one")
        one.sql(material("Botany", "pdf", 5))
        val two = Replica(root, "two", one.database)
        val key = "'reader.read.' || (SELECT uid FROM material WHERE title = 'Botany')"

        one.sql("INSERT INTO meta (key, value) VALUES ($key, '1')")
        two.sql(place("Botany", 2))
        settle(one, two)
        assertEquals(listOf("Botany|1"), two.texts(MARKS))

        two.sql("UPDATE meta SET value = '0' WHERE key = $key")
        one.sql("UPDATE material SET title = title WHERE id = ${idOf("material", "title", "Botany")}")
        settle(one, two)
        assertEquals(listOf("Botany|0"), one.texts(MARKS))
    }
}
