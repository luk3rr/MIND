/*
 * Filename: SyncFormatTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.store.CardScheduleRow
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

internal const val STAMP = "2026-03-10T15:00:00.000Z"
internal const val FORMAT_NOW = 1_773_154_800_000L

/** The synced tables with an identifier of their own. */
internal val IDENTIFIED = listOf(
    "material", "chunk", "generation_run", "item", "topic", "review_log", "attempt", "pretest_attempt",
    "study_session", "chat_message",
)

internal val ALL_SYNCED = IDENTIFIED + listOf("card_state", "image", "meta")

/** A fictional workspace in the frozen format, with a row of every synced table. */
internal val FICTIONAL_ROWS = listOf(
    "INSERT INTO material (title, kind, filename, stored_path, status, job_id, created_at) VALUES " +
        "('Botany', 'text', 'botany.txt', 'files/1/botany.txt', 'ready', 1, '2026-01-01T10:00:00.000Z')",
    "INSERT INTO chunk (material_id, ordinal, text) VALUES (1, 0, 'Chlorophyll absorbs light.')",
    "INSERT INTO chunk (material_id, ordinal, text) VALUES (1, 1, 'Roots take in water.')",
    "INSERT INTO topic (name) VALUES ('Plants')",
    "INSERT INTO generation_run (kind, subtype, material_id, model, requested, created_at) VALUES " +
        "('card', 'basic', 1, 'fake', 2, '2026-01-01T11:00:00.000Z')",
    "INSERT INTO item (run_id, kind, subtype, payload_json, status, topic_id, chunk_id, created_at, approved_at) " +
        "VALUES (1, 'card', 'basic', '{}', 'approved', 1, 1, '2026-01-01T12:00:00.000Z', '2026-01-02T12:00:00.000Z')",
    "INSERT INTO card_state (item_id, fsrs_json, due, updated_at) VALUES (1, '{}', '2026-02-01', '$STAMP')",
    "INSERT INTO review_log (item_id, rating, reviewed_at, day) VALUES (1, 3, '2026-01-03T09:00:00.000Z', " +
        "'2026-01-03')",
    "INSERT INTO attempt (item_id, answer, correct, answered_at, day) VALUES (1, 'A', 1, " +
        "'2026-01-03T10:00:00.000Z', '2026-01-03')",
    "INSERT INTO pretest_attempt (item_id, round_id, answer, correct, answered_at, day) VALUES (1, 'r', 'B', 0, " +
        "'2026-01-03T11:00:00.000Z', '2026-01-03')",
    "INSERT INTO study_session (started_at, ended_at, seconds, source, day, material_id, topic_id) VALUES " +
        "('2026-01-03T09:00:00.000Z', '2026-01-03T09:10:00.000Z', 600, 'review', '2026-01-03', 1, 1)",
    "INSERT INTO chat_message (question, answer, supported, citations_json, created_at) VALUES " +
        "('Why green?', 'Light.', 1, '[]', '2026-01-04T09:00:00.000Z')",
    "INSERT INTO image (hash, ext, mime, bytes, width, height, created_at) VALUES " +
        "('abc', 'png', 'image/png', 10, 1, 1, '2026-01-04T09:00:00.000Z')",
    "INSERT INTO meta (key, value) VALUES ('new_per_day', '10')",
    "INSERT INTO meta (key, value) VALUES ('time.idleSeconds', '90')",
    "INSERT INTO meta (key, value) VALUES ('reader.lastPage.1', '7')",
    "INSERT INTO meta (key, value) VALUES ('reader.lastPage.99', '3')",
)

/** How long a test waits for a database that a running device is writing in the background. */
private const val BUSY_WAIT_MS = 10_000
private const val LOCKED_RETRY_MS = 50L

/**
 * Opens [database] and runs [block] over it. A device running in the background may hold the database for a moment
 * (Windows also reports a WAL recovery in progress as locked), so a locked database is tried again for a while.
 */
internal fun <T> open(database: File, block: (SQLiteConnection) -> T): T {
    val until = System.currentTimeMillis() + BUSY_WAIT_MS
    while (true) {
        try {
            return BundledSQLiteDriver().open(database.absolutePath).use { connection ->
                connection.execSQL("PRAGMA busy_timeout = $BUSY_WAIT_MS")
                connection.execSQL("PRAGMA foreign_keys = ON")
                block(connection)
            }
        } catch (error: SQLiteException) {
            if ("locked" !in error.message.orEmpty() || System.currentTimeMillis() > until) throw error
            Thread.sleep(LOCKED_RETRY_MS)
        }
    }
}

internal fun SQLiteConnection.sqlTexts(sql: String): List<String> = prepare(sql).use { statement ->
    buildList {
        while (statement.step()) {
            add(
                (0 until statement.getColumnCount()).joinToString("|") {
                    if (statement.isNull(it)) "∅" else statement.getText(it)
                },
            )
        }
    }
}

internal fun File.sqlTexts(sql: String) = open(this) { it.sqlTexts(sql) }

internal fun File.runSql(vararg statements: String) = open(this) { connection ->
    statements.forEach(connection::execSQL)
}

/** The columns the frozen format has, row by row, so two formats can be compared. */
private fun File.contents(): Map<String, List<String>> = open(this) { connection ->
    ALL_SYNCED.associateWith { table ->
        val columns = connection.sqlTexts("SELECT name FROM pragma_table_info('$table')")
            .filterNot { it in columnsAfterFreeze }
        connection.sqlTexts("SELECT ${columns.joinToString()} FROM $table ORDER BY 1")
    }
}

private fun File.identifiers(): List<String> =
    IDENTIFIED.flatMap { table -> sqlTexts("SELECT '$table', id, uid FROM $table ORDER BY id") }

internal fun File.changes(): List<String> = sqlTexts("SELECT entity, uid FROM change ORDER BY seq")

/** The conversion of a workspace to the format that can be synchronized row by row, and the log of its changes. */
@Suppress("TooManyFunctions") // one test per behaviour
class SyncFormatTest {
    private val root = scratchFolder("mind-format")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun frozen(name: String): File {
        val database = File(root, "$name/workspace.db")
        database.parentFile.mkdirs()
        migrateFile(database, frozenMigrations)
        database.runSql(*FICTIONAL_ROWS.toTypedArray())
        return database
    }

    private fun converted(name: String) = frozen(name).also { migrateFile(it) }

    @Test
    fun theConversionKeepsEveryRowAndNotesNoChange() {
        val database = frozen("a")
        val before = database.contents()
        migrateFile(database)
        val after = database.contents()
        ALL_SYNCED.minus("meta").forEach { assertEquals(before.getValue(it), after.getValue(it), it) }
        val uid = database.sqlTexts("SELECT uid FROM material").single()
        assertEquals(
            listOf("new_per_day|10", "reader.lastPage.$uid|7", "time.idleSeconds|90"),
            database.sqlTexts("SELECT key, value FROM meta ORDER BY key"),
        )
        assertEquals(emptyList(), database.changes())
        assertEquals(listOf("ok"), database.sqlTexts("PRAGMA integrity_check"))
        assertEquals(emptyList(), database.sqlTexts("PRAGMA foreign_key_check"))
    }

    @Test
    fun copiesConvertedApartAgreeOnTheRowsTheyShared() {
        val copies = listOf("a", "b", "c").map(::converted)
        val identifiers = copies.map { it.identifiers() }
        assertEquals(identifiers[0], identifiers[1])
        assertEquals(identifiers[0], identifiers[2])
        assertEquals(11, identifiers[0].size)
        assertTrue(identifiers[0].none { it.endsWith("∅") })
    }

    @Test
    fun rowsMadeOnDifferentDevicesNeverShareAnIdentifier() {
        val copies = listOf("a", "b", "c").map(::converted)
        copies.forEach {
            it.runSql("INSERT INTO topic (name) VALUES ('New')")
        }
        val made = copies.map { it.sqlTexts("SELECT uid FROM topic WHERE name = 'New'").single() }
        assertEquals(3, made.toSet().size)
        assertTrue(made.all { it.length == 32 })
    }

    @Test
    fun theSearchStillFindsTheTextAndFollowsItsChanges() {
        val database = converted("a")
        fun found(word: String) = database.sqlTexts("SELECT rowid FROM chunk_fts WHERE chunk_fts MATCH '$word'")
        assertEquals(listOf("1"), found("chlorophyll"))
        database.runSql("INSERT INTO chunk_fts (chunk_fts, rank) VALUES ('integrity-check', 1)")
        database.runSql("UPDATE chunk SET role = 'body' WHERE id = 1", "UPDATE chunk SET text = 'Stems.' WHERE id = 2")
        database.runSql("INSERT INTO chunk_fts (chunk_fts, rank) VALUES ('integrity-check', 1)")
        assertEquals(listOf("2"), found("stems"))
        assertEquals(emptyList(), found("roots"))
    }

    @Test
    fun everyWriteOfASyncedRowIsNotedAndTheDeviceDataIsNot() {
        val database = converted("a")
        database.runSql("UPDATE material SET job_id = 9, analysis_job_id = 9")
        database.runSql("UPDATE meta SET value = '60' WHERE key = 'time.idleSeconds'")
        database.runSql("INSERT INTO meta (key, value) VALUES ('sync.vector', '{}')")
        database.runSql("INSERT INTO job (type, created_at) VALUES ('ingest', '$STAMP')")
        assertEquals(emptyList(), database.changes())
        IDENTIFIED.minus("chunk").forEach { table ->
            val column = database.sqlTexts("SELECT name FROM pragma_table_info('$table')").first {
                it != "id" &&
                    it != "uid"
            }
            database.runSql("UPDATE $table SET $column = $column WHERE id = 1")
        }
        database.runSql("UPDATE chunk SET unit = 1 WHERE id = 1")
        database.runSql("UPDATE card_state SET reps = 1", "UPDATE image SET width = 2")
        database.runSql("UPDATE meta SET value = '12' WHERE key = 'new_per_day'")
        val noted = database.changes()
        assertEquals(ALL_SYNCED.sorted(), noted.map { it.substringBefore('|') }.sorted())
        val item = database.sqlTexts("SELECT uid FROM item").single()
        assertTrue("card_state|$item" in noted)
        assertTrue("image|abc" in noted)
        assertTrue("meta|new_per_day" in noted)
    }

    @Test
    fun aRowKeepsOneChangeAndItsStampNeverGoesBack() = runBlocking {
        val database = converted("a")
        var now = FORMAT_NOW
        val store = SqlWritableWorkspaceStore(writableDriver(database.path), writer = ChangeWriter("dev-a") { now })
        store.write { saveMeta("daily_goal", "30") }
        store.write { saveCardState(CardScheduleRow(1, "{}", "2026-03-01", 1, 1, 0), STAMP) }
        now = FORMAT_NOW - 60_000
        store.write { saveMeta("daily_goal", "35") }
        store.close()
        assertEquals(
            listOf("card_state|2|${FORMAT_NOW + 1}|dev-a", "meta|3|${FORMAT_NOW + 2}|dev-a"),
            database.sqlTexts("SELECT entity, seq, stamp, device FROM change ORDER BY seq"),
        )
        assertEquals(listOf("1"), database.sqlTexts("SELECT count(*) FROM card_state"))
    }

    @Test
    fun aWriteThatFailsNotesNothing() = runBlocking {
        val database = converted("a")
        val store =
            SqlWritableWorkspaceStore(writableDriver(database.path), writer = ChangeWriter("dev-a") { FORMAT_NOW })
        assertFails {
            store.write {
                saveMeta("daily_goal", "30")
                error("boom")
            }
        }
        store.close()
        assertEquals(emptyList(), database.changes())
    }

    @Test
    fun eachDataFolderWritesAsItselfEvenOverACopiedDatabase() = runBlocking {
        val written = listOf("one", "two").map { name ->
            val dir = File(root, name)
            val database = File(dir, "workspaces/w/workspace.db")
            database.parentFile.mkdirs()
            converted("shared-$name").copyTo(database)
            repeat(2) {
                val store = BundledStoreFactory().openWritableWorkspace(dir.path, "w")
                store.write { saveMeta("daily_goal", "3$it") }
                store.close()
            }
            assertEquals(File(dir, WRITER_ID_FILE).readText(), database.sqlTexts("SELECT device FROM change").single())
            database.sqlTexts("SELECT device FROM change").single()
        }
        assertEquals(2, written.toSet().size)
    }

    @Test
    fun aCopyIsKeptBeforeTheConversionAndOnlyThen() = runBlocking {
        val database = frozen("data/workspaces/w")
        val before = database.contents()
        val dir = File(root, "data")
        BundledStoreFactory().migrate(dir.path, "w", STAMP)
        BundledStoreFactory().migrate(dir.path, "w", STAMP)
        val copy = File(database.parentFile, FORMAT_BACKUPS).listFiles().orEmpty().single()
        assertEquals("workspace-2026-03-10T15-00-00.000Z-before-0009_sync_format.db", copy.name)
        assertEquals(before, copy.contents())
        assertEquals(frozenMigrations.map { it.id }, copy.sqlTexts("SELECT id FROM _migrations ORDER BY id"))
    }

    @Test
    fun nothingIsConvertedWhenTheCopyCannotBeMade() = runBlocking {
        val database = frozen("data/workspaces/w")
        // A file where the folder of the copies would be.
        File(database.parentFile, FORMAT_BACKUPS).writeText("in the way")
        assertFails { BundledStoreFactory().migrate(File(root, "data").path, "w", STAMP) }
        assertEquals(frozenMigrations.map { it.id }, database.sqlTexts("SELECT id FROM _migrations ORDER BY id"))
    }

    @Test
    fun aConversionThatStopsInTheMiddleLeavesTheOldFormat() {
        val database = frozen("a")
        val before = database.contents()
        val sync = GeneratedMigrations.workspace.first { it.id.startsWith("0009") }
        val broken = Migration(sync.id, sync.sql + "\n--> statement-breakpoint\nSELECT * FROM nowhere")
        assertFails { migrateFile(database, frozenMigrations + broken) }
        assertEquals(before, database.contents())
        assertEquals(listOf("0"), database.sqlTexts("SELECT count(*) FROM sqlite_master WHERE name = 'change'"))
        migrateFile(database)
        assertEquals(emptyList(), database.changes())
    }
}
