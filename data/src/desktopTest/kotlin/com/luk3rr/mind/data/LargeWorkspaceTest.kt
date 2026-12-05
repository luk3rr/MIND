/*
 * Filename: LargeWorkspaceTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

private const val MATERIALS = 100
private const val CHUNKS_PER_MATERIAL = 300
private const val RUNS = 600
private const val ITEMS = 12_000
private const val REVIEWS = 120_000
private const val ATTEMPTS = 30_000

private const val DATE = "strftime('%Y-%m-%dT%H:%M:%fZ', '2026-01-01', '+' || n || ' minutes')"
private const val DAY = "strftime('%Y-%m-%d', '2026-01-01', '+' || (n % 70) || ' days')"

/** The rows `1..count` of a recursive table `s(n)`, for the statement that follows. */
private fun counted(count: Int) = "WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < $count) "

private const val FSRS = """{"due":"2026-03-10T10:00:00.000Z","stability":10,"difficulty":5,"scheduled_days":10,""" +
    """"reps":3,"lapses":0,"learning_steps":0,"state":2,"last_review":"2026-02-28T10:00:00.000Z"}"""

private val STATEMENTS = listOf(
    counted(MATERIALS) + "INSERT INTO material (id, title, kind, filename, stored_path, status, created_at) " +
        "SELECT n, 'Invented ' || n, 'text', 'a.txt', 'files/' || n || '/a.txt', 'ready', $DATE FROM s",
    counted(MATERIALS * CHUNKS_PER_MATERIAL) + "INSERT INTO chunk (id, material_id, ordinal, page, text) " +
        "SELECT n, 1 + (n - 1) / $CHUNKS_PER_MATERIAL, (n - 1) % $CHUNKS_PER_MATERIAL, 1, " +
        "'invented word' || (n % 500) || ' ' || hex(zeroblob(700)) FROM s",
    counted(20) + "INSERT INTO topic (id, name) SELECT n, 'Topic ' || n FROM s",
    counted(RUNS) + "INSERT INTO generation_run (id, kind, subtype, material_id, topic_id, model, requested, " +
        "generated, approved, approved_unedited, discarded_review, status, created_at) " +
        "SELECT n, 'card', 'qa', 1 + n % $MATERIALS, 1 + n % 20, 'fake', 20, 20, 17, 12, 1, 'done', $DATE FROM s",
    counted(ITEMS) + "INSERT INTO item (id, run_id, kind, subtype, payload_json, status, topic_id, chunk_id, " +
        "source_title, edited, created_at, approved_at) " +
        "SELECT n, 1 + (n - 1) / 20, 'card', 'qa', '{\"front\":\"Card ' || n || '\",\"back\":\"Answer\"}', " +
        "CASE n % 20 WHEN 0 THEN 'discarded' WHEN 1 THEN 'draft' ELSE 'approved' END, 1 + n % 20, " +
        "1 + n % ${MATERIALS * CHUNKS_PER_MATERIAL}, 'Invented', n % 3 = 0, $DATE, " +
        "CASE WHEN n % 20 > 2 THEN $DATE END FROM s",
    "INSERT INTO card_state (item_id, fsrs_json, due, state, reps, lapses, updated_at) " +
        "SELECT id, '$FSRS', strftime('%Y-%m-%dT%H:%M:%fZ', '2026-03-10', (id % 40 - 20) || ' hours'), 2, 3, 0, " +
        "'2026-03-01T00:00:00.000Z' FROM item WHERE status = 'approved' AND id % 5 <> 0",
    counted(REVIEWS) + "INSERT INTO review_log (id, item_id, rating, reviewed_at, previous_state_json, day) " +
        "SELECT n, 1 + n % $ITEMS, 1 + n % 4, $DATE, '{}', $DAY FROM s",
    counted(ATTEMPTS) + "INSERT INTO attempt (id, item_id, answer, correct, answered_at, day, release_at, seen_at) " +
        "SELECT n, 1 + n % $ITEMS, 'A', n % 3 > 0, $DATE, $DAY, $DATE, $DATE FROM s",
)

private val CONVERSION_LIMIT = 30.seconds
private const val GROWTH_LIMIT = 1.25

/** A large invented workspace, the size of the one the synchronization study measured. */
internal fun fillLarge(database: File) {
    BundledSQLiteDriver().open(database.absolutePath).use { connection ->
        connection.execSQL("BEGIN")
        STATEMENTS.forEach(connection::execSQL)
        connection.execSQL("COMMIT")
        connection.execSQL("PRAGMA wal_checkpoint(TRUNCATE)")
    }
}

class LargeWorkspaceTest {
    @Test
    fun aLargeWorkspaceConvertsInTimeWithoutGrowingMuch() {
        val workspace = Files.createTempDirectory("mind-large").toFile()
        try {
            val database = File(workspace, "workspace.db")
            migrateFile(database, frozenMigrations)
            fillLarge(database)
            val before = database.length()

            val taken = measureTime {
                keepCopyBeforeMigrating(workspace.absolutePath, GeneratedMigrations.workspace, "2026-03-10T15:00:00Z")
                migrateFile(database)
            }

            val growth = database.length().toDouble() / before
            println("large workspace: $before bytes converted in $taken, grown $growth times")
            assertTrue(taken <= CONVERSION_LIMIT, "converted in $taken")
            assertTrue(growth <= GROWTH_LIMIT, "grew $growth times")
        } finally {
            workspace.deleteRecursively()
        }
    }
}
