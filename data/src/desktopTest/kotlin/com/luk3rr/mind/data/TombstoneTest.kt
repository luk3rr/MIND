/*
 * Filename: TombstoneTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.ImageRow
import com.luk3rr.mind.core.store.WorkspaceWriter
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The tables whose rows the app deletes; each has a view of what is left. */
private val MARKED = listOf(
    "material", "material_folder", "material_tag", "topic", "card_state", "review_log", "study_session",
    "chat_message", "image",
)

/** The tables read through a view, because of what they hold or what they point to. */
private val VIEWED = MARKED + listOf("chunk", "item", "generation_run")

/** More fictional rows, so that every deletion leaves something behind to compare. */
private val MORE_ROWS = listOf(
    "INSERT INTO material (title, kind, filename, stored_path, status, created_at) VALUES " +
        "('Zoology', 'text', 'zoology.txt', 'files/2/zoology.txt', 'ready', '2026-01-05T10:00:00.000Z')",
    "INSERT INTO chunk (material_id, ordinal, text) VALUES (2, 0, 'Gills take in oxygen from water.')",
    "INSERT INTO topic (name) VALUES ('Animals')",
    "INSERT INTO topic (name) VALUES ('Fish')",
    "INSERT INTO generation_run (kind, subtype, material_id, topic_id, model, requested, created_at) VALUES " +
        "('card', 'basic', 2, 2, 'fake', 1, '2026-01-05T11:00:00.000Z')",
    "INSERT INTO item (run_id, kind, subtype, payload_json, status, topic_id, chunk_id, created_at) " +
        "VALUES (2, 'card', 'basic', '{}', 'approved', 3, 3, '2026-01-05T12:00:00.000Z')",
    "INSERT INTO card_state (item_id, fsrs_json, due, updated_at) VALUES (2, '{}', '2026-02-02', '$STAMP')",
    "INSERT INTO review_log (item_id, rating, reviewed_at, day) VALUES (2, 1, '2026-01-06T09:00:00.000Z', " +
        "'2026-01-06')",
    "INSERT INTO study_session (started_at, ended_at, seconds, source, day, material_id, topic_id) VALUES " +
        "('2026-01-06T09:00:00.000Z', '2026-01-06T09:05:00.000Z', 300, 'practice', '2026-01-06', 2, 2)",
)

/** One deletion: what the app writes, and what removing the rows used to be. */
private class Deletion(val name: String, val write: WorkspaceWriter.() -> Unit, val removal: List<String>)

private val DELETIONS = listOf(
    Deletion("material", { deleteMaterial(1) }, listOf("DELETE FROM material WHERE id = 1")),
    Deletion("topic", { deleteTopic(2) }, listOf("DELETE FROM topic WHERE id = 2")),
    Deletion(
        "merge",
        { mergeTopics(3, 1) },
        listOf("UPDATE item SET topic_id = 1 WHERE topic_id = 3", "DELETE FROM topic WHERE id = 3"),
    ),
    Deletion("card state", { deleteCardState(2) }, listOf("DELETE FROM card_state WHERE item_id = 2")),
    Deletion("review", { deleteReview(2) }, listOf("DELETE FROM review_log WHERE id = 2")),
    Deletion("session", { deleteSession(2) }, listOf("DELETE FROM study_session WHERE id = 2")),
    Deletion("chat", { clearChats() }, listOf("DELETE FROM chat_message")),
    Deletion("picture", { deleteImage("abc") }, listOf("DELETE FROM image WHERE hash = 'abc'")),
)

/** Deleting marks a row and the app reads as if it had been removed. */
@Suppress("TooManyFunctions") // one test per behaviour
class TombstoneTest {
    private val root = scratchFolder("mind-tombstone")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun workspace(name: String): File {
        val database = File(root, "$name/workspace.db")
        database.parentFile.mkdirs()
        migrateFile(database, frozenMigrations)
        database.runSql(*(FICTIONAL_ROWS + MORE_ROWS).toTypedArray())
        migrateFile(database)
        return database
    }

    private fun writing(database: File, block: suspend (SqlWritableWorkspaceStore) -> Unit) = runBlocking {
        val store = SqlWritableWorkspaceStore(writableDriver(database.path), writer = ChangeWriter("a") { FORMAT_NOW })
        try {
            block(store)
        } finally {
            store.close()
        }
    }

    /** What the views of [database] (or its tables, once rows were removed) hold, without the columns of the marks. */
    private fun File.visible(prefix: String): Map<String, List<String>> = VIEWED.associateWith { table ->
        val columns = sqlTexts("SELECT name FROM pragma_table_info('$table')").filterNot { it in columnsAfterFreeze }
        sqlTexts("SELECT ${columns.joinToString()} FROM $prefix$table ORDER BY 1")
    }

    /** The same rows removed for real, as the format before the marks did. */
    private fun File.removeForReal(statements: List<String>) {
        val guards =
            sqlTexts("SELECT name FROM sqlite_master WHERE type = 'trigger' AND name LIKE '%\\_bd' ESCAPE '\\'")
        runSql(*(guards.map { "DROP TRIGGER $it" } + statements).toTypedArray())
    }

    @Test
    fun whatIsReadAfterEachDeletionIsWhatRemovingTheRowsLeft() {
        DELETIONS.forEach { deletion ->
            val marked = workspace("marked-${deletion.name}")
            val removed = workspace("removed-${deletion.name}")
            writing(marked) { store -> store.write { deletion.write(this) } }
            removed.removeForReal(deletion.removal)
            val expected = removed.visible("")
            marked.visible("live_").forEach { (table, rows) ->
                assertEquals(expected.getValue(table), rows, "${deletion.name}: $table")
            }
            assertEquals(listOf("ok"), marked.sqlTexts("PRAGMA integrity_check"))
        }
    }

    @Test
    fun theDatabaseRefusesToRemoveASyncedRow() {
        val database = workspace("a")
        ALL_SYNCED.forEach { table ->
            val where = if (table == "meta") " WHERE key = 'new_per_day'" else ""
            val refused = assertFailsWith<Exception>(table) { database.runSql("DELETE FROM $table$where") }
            assertContains(refused.message.orEmpty(), "never removed")
        }
    }

    @Test
    fun aDeletionIsNotedAsAChangeWithItsTime() {
        val database = workspace("a")
        writing(database) { store -> store.write { deleteMaterial(1) } }
        assertEquals(listOf("material"), database.changes().map { it.substringBefore('|') })
        assertEquals(
            listOf("2026-03-10T15:00:00.000Z"),
            database.sqlTexts("SELECT deleted_at FROM material WHERE id = 1"),
        )
    }

    @Test
    fun theSearchLeavesOutTheTextOfADeletedMaterial() {
        val database = workspace("a")
        writing(database) { store ->
            assertEquals(2, store.search("water", 10).size)
            store.write { deleteMaterial(1) }
            assertEquals(listOf(2), store.search("water", 10).map { it.materialId })
        }
        // The text stays in the database until the marks are cleaned.
        assertEquals(listOf("2"), database.sqlTexts("SELECT count(*) FROM chunk WHERE material_id = 1"))
    }

    @Test
    fun whatWasDeletedCanBeMadeAgain() {
        val database = workspace("a")
        writing(database) { store ->
            store.write { deleteTopic(1) }
            assertNull(store.topicIdByLowerName("plants"))
            store.write { insertTopic("Plants") }
            assertEquals(4, store.topicIdByLowerName("plants"))

            store.write { deleteImage("abc") }
            assertNull(store.imageRow("abc"))
            store.write { insertImage(ImageRow("abc", "png", "image/png", 12, 2, 2, false), STAMP) }
            assertEquals(12, store.imageRow("abc")?.bytes)

            store.write { deleteCardState(1) }
            assertNull(store.cardState(1))
            store.write { saveCardState(CardScheduleRow(1, "{}", "2026-04-01", 1, 1, 0), STAMP) }
            assertEquals("2026-04-01", store.cardState(1)?.due)
        }
        assertEquals(listOf("1"), database.sqlTexts("SELECT count(*) FROM image"))
        assertEquals(listOf("2"), database.sqlTexts("SELECT count(*) FROM card_state"))
    }

    /** A query that reads a table directly would show what was deleted; the views are the only way in. */
    @Test
    fun noQueryOfTheAppReadsATableThatHasAView() {
        val root = generateSequence(File("").absoluteFile) {
            it.parentFile
        }.first { File(it, "settings.gradle.kts").isFile }
        val direct = Regex("(?<!DELETE )\\b(FROM|JOIN)\\s+(${VIEWED.joinToString("|")})\\b")
        // The views themselves, the planning, which keeps its marks in a database of its own, and what in the
        // exchange has to see the rows that are gone (the originals of deleted materials are removed everywhere).
        val exempt = setOf("Views.sq", "SqlPlanningStore.kt", "NameJoins.kt", "DeletedText.kt", "MaterialOriginals.kt")
        val offending = File(root, "data/src").walk()
            .filter { it.extension in setOf("kt", "sq") && "Test" !in it.path && it.name !in exempt }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { line, text ->
                    "${file.name}:${line + 1}".takeIf { direct.containsMatchIn(text) }
                }
            }
            .toList()
        assertEquals(emptyList(), offending)
    }
}
