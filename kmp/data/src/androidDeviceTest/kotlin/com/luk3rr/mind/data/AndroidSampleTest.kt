/*
 * Filename: AndroidSampleTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.Contract
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ItemList
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyNextOutput
import com.luk3rr.mind.core.fsrs.FsrsScheduler
import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.ReviewLogRow
import com.luk3rr.mind.core.study.Rating
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The SQLite flag `SQLITE_OPEN_READONLY`. */
private const val SQLITE_OPEN_READONLY = 1

private object Anchor

/** 2026-03-10T15:00:00.000Z, the clock the sample was built with. */
private const val SAMPLE_NOW = 1_773_154_800_000L

private val KNOWN =
    KnownMigrations(
        app = GeneratedMigrations.app.map { it.id },
        workspace = GeneratedMigrations.workspace.map { it.id },
    )

private fun copySample(): File {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val dir = File(context.cacheDir, "sample-${System.nanoTime()}")
    for (path in listOf("app.db", "workspaces/sample/workspace.db")) {
        val target = File(dir, path).also { it.parentFile?.mkdirs() }
        checkNotNull(Anchor::class.java.getResourceAsStream("/parity/db/sample/$path")).use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
    }
    return dir
}

private fun sha256(file: File): String =
    MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

/** Runs on the emulator or a device: the real Android SQLite, not a simulation. */
class AndroidSampleTest {
    private fun goldenItems(): ItemList {
        val text = checkNotNull(Anchor::class.java.getResource("/parity/contract/items-list.json")).readText()
        val payload = Json.parseToJsonElement(text).jsonObject.getValue("output").jsonObject
            .getValue("valid").jsonArray.first().jsonObject.getValue("payload").toString()
        return assertIs<Result.Ok<ItemList>>(Contract.decode(ItemList.serializer(), payload)).data
    }

    @Test
    fun listsTheItemsLikeTheTypeScriptHandlersAndLeavesTheFilesUntouched() = runBlocking {
        val dir = copySample()
        val files = listOf(File(dir, "app.db"), File(dir, "workspaces/sample/workspace.db"))
        val before = files.map(::sha256)
        val core = DefaultCoreApi(BundledStoreFactory(), dir.absolutePath, KNOWN) { SAMPLE_NOW }
        assertIs<Result.Ok<*>>(core.listWorkspaces())
        assertIs<Result.Ok<*>>(core.openWorkspace(1))
        assertEquals(goldenItems(), assertIs<Result.Ok<ItemList>>(core.listItems(1)).data)
        core.close()
        assertEquals(before, files.map(::sha256))
        files.forEach { file ->
            val wal = File(file.path + "-wal")
            assertTrue(!wal.exists() || wal.length() == 0L, "the WAL of ${file.name} must stay empty")
        }
    }

    @Test
    fun theBundledSqliteHasFts5AndWal() {
        val dir = copySample()
        val path = File(dir, "workspaces/sample/workspace.db").absolutePath
        BundledSQLiteDriver().open(path, SQLITE_OPEN_READONLY).use { connection ->
            connection.prepare("PRAGMA journal_mode").use { statement ->
                assertTrue(statement.step())
                assertEquals("wal", statement.getText(0))
            }
            connection.prepare(
                "SELECT COUNT(*) FROM chunk_fts WHERE chunk_fts MATCH 'photosynthesis'",
            ).use { statement ->
                assertTrue(statement.step())
                assertEquals(1, statement.getLong(0).toInt())
            }
        }
    }

    @Test
    fun theSystemSqliteStillLacksFts5() {
        // Documents why the app bundles its own SQLite: the one of Android has no FTS5 module.
        val dir = copySample()
        val file = File(dir, "workspaces/sample/workspace.db")
        val database = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        database.use {
            val failure =
                runCatching {
                    it.rawQuery("SELECT COUNT(*) FROM chunk_fts WHERE chunk_fts MATCH 'photosynthesis'", null)
                        .use { cursor -> cursor.moveToFirst() }
                }.exceptionOrNull()
            assertTrue(failure?.message?.contains("fts5") == true, "expected a missing fts5 module: $failure")
        }
    }

    @Test
    fun refusesADatabaseWithAnUnknownMigration() = runBlocking {
        val dir = copySample()
        val file = File(dir, "workspaces/sample/workspace.db")
        BundledSQLiteDriver().open(file.absolutePath).use { connection ->
            connection.prepare(
                "INSERT INTO _migrations (id, applied_at) VALUES ('9999_future.sql', 'x')",
            ).use { it.step() }
        }
        val core = DefaultCoreApi(BundledStoreFactory(), dir.absolutePath, KNOWN) { SAMPLE_NOW }
        val failure = assertIs<Result.Fail>(core.openWorkspace(1))
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, failure.error.code)
        core.close()
    }

    @Test
    fun listsTenThousandItemsInUnderTwoSeconds() = runBlocking {
        val dir = copySample()
        val file = File(dir, "workspaces/sample/workspace.db")
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.beginTransaction()
            for (number in 1..10_000) {
                db.execSQL(
                    "INSERT INTO item (run_id, kind, subtype, payload_json, status, topic_id, chunk_id, " +
                        "source_title, source_page, quote, origin, created_at) VALUES " +
                        "(1, 'card', 'qa', '{\"front\":\"Card $number\",\"back\":\"Answer $number\"}', " +
                        "'approved', 1, 1, 'Sample notes', 1, 'q', 'generated', '2026-03-10T15:00:00.000Z')",
                )
            }
            db.setTransactionSuccessful()
            db.endTransaction()
        }
        val core = DefaultCoreApi(BundledStoreFactory(), dir.absolutePath, KNOWN) { SAMPLE_NOW }
        core.openWorkspace(1)
        val start = System.nanoTime()
        val items = assertIs<Result.Ok<ItemList>>(core.listItems(1)).data.items
        val milliseconds = (System.nanoTime() - start) / 1_000_000
        println("MIND_PERF listed ${items.size} items in $milliseconds ms")
        assertTrue(items.size >= 10_000)
        assertTrue(milliseconds < 2_000, "listing took $milliseconds ms")
        core.close()
    }

    @Test
    fun everyGoldenCardOfTheTypeScriptHandlerIsReproducedOnAndroid() = runBlocking {
        val dir = copySample()
        val core = DefaultCoreApi(BundledStoreFactory(), dir.absolutePath, KNOWN) { SAMPLE_NOW }
        core.openWorkspace(1)
        val text = checkNotNull(Anchor::class.java.getResource("/parity/contract/study-next.json")).readText()
        val outputs = Json.parseToJsonElement(text).jsonObject.getValue("output").jsonObject
            .getValue("valid").jsonArray
        assertTrue(outputs.size >= 4)
        for (entry in outputs) {
            val payload = entry.jsonObject.getValue("payload").toString()
            val expected = checkNotNull(
                assertIs<Result.Ok<StudyNextOutput>>(Contract.decode(StudyNextOutput.serializer(), payload)).data.card,
            )
            assertEquals(expected, assertIs<Result.Ok<CardView>>(core.cardView(1, expected.itemId)).data)
        }
        core.close()
    }

    @Test
    fun aClaimedCopyIsWrittenAndReadBackOnTheRealAndroidSqlite() = runBlocking {
        val dir = copySample()
        val core = DefaultCoreApi(BundledStoreFactory(), dir.absolutePath, KNOWN) { SAMPLE_NOW }
        core.openWorkspace(1)
        val refused = core.writing(1) { Result.Ok(Unit) }
        assertEquals(ErrorCode.VALIDATION_ERROR, assertIs<Result.Fail>(refused).error.code)
        val claimed = assertIs<Result.Ok<*>>(core.claimDataFolder(1))
        assertTrue(claimed.warnings.isEmpty())
        assertTrue(File(dir, FOLDER_MARKER_FILE).isFile)
        val schedule = FsrsScheduler().review(null, Rating.GOOD, SAMPLE_NOW)
        val row = CardScheduleRow(3, schedule.fsrsJson, schedule.due, schedule.state, schedule.reps, schedule.lapses)
        val read = core.writing(1) { store ->
            store.write {
                saveCardState(row, "2026-03-10T15:00:00.000Z")
                addReview(ReviewLogRow(3, 3, "2026-03-10T15:00:00.000Z", null, 4_200L, "2026-03-10"))
            }
            Result.Ok(store.cardState(3))
        }
        assertEquals(row, assertIs<Result.Ok<CardScheduleRow?>>(read).data)
        core.close()
    }
}
