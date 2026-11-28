/*
 * Filename: SampleWorkspaceTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.Contract
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ItemList
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyNextOutput
import com.luk3rr.mind.core.contract.WorkspaceList
import com.luk3rr.mind.core.store.FOLDER_NOT_CLAIMED
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.WRITER_ACTIVE
import com.luk3rr.mind.core.store.WRITER_LOCK_FILE
import com.luk3rr.mind.data.app.AppDatabase
import com.luk3rr.mind.data.workspace.WorkspaceDatabase
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The SQLite flag `SQLITE_OPEN_READONLY`. */
private const val SQLITE_OPEN_READONLY = 1

/** 2026-03-10T15:00:00.000Z, the clock the sample was built with. */
private const val SAMPLE_NOW = 1_773_154_800_000L

private val KNOWN =
    KnownMigrations(
        app = GeneratedMigrations.app.map { it.id },
        workspace = GeneratedMigrations.workspace.map { it.id },
    )

private fun api(dir: File) = DefaultCoreApi(BundledStoreFactory(), dir.absolutePath, KNOWN) { SAMPLE_NOW }

private fun goldenPayload(file: String): String = Json.parseToJsonElement(fixtureText("contract/$file.json"))
    .jsonObject.getValue("output").jsonObject.getValue("valid").jsonArray.first()
    .jsonObject.getValue("payload").toString()

private fun writable(file: File): SqlDriver = BundledSqlDriver(BundledSQLiteDriver().open(file.absolutePath))

private fun inMemory(): SqlDriver = BundledSqlDriver(BundledSQLiteDriver().open(":memory:"))

private fun rows(driver: SqlDriver, sql: String, columns: Int): List<List<String?>> = driver.executeQuery(
    null,
    sql,
    { cursor ->
        val result = mutableListOf<List<String?>>()
        while (cursor.next().value) result += (0 until columns).map { cursor.getString(it) }
        QueryResult.Value(result)
    },
    0,
).value

class CardViewParityTest {
    @Test
    fun everyGoldenCardOfTheTypeScriptHandlerIsReproduced() = runBlocking {
        val core = api(copySampleDataDir())
        core.openWorkspace(1)
        val outputs = Json.parseToJsonElement(fixtureText("contract/study-next.json")).jsonObject
            .getValue("output").jsonObject.getValue("valid").jsonArray
        assertTrue(outputs.size >= 4)
        for (entry in outputs) {
            val golden = assertIs<Result.Ok<StudyNextOutput>>(
                Contract.decode(StudyNextOutput.serializer(), entry.jsonObject.getValue("payload").toString()),
            ).data.card
            val expected = checkNotNull(golden)
            val actual = assertIs<Result.Ok<CardView>>(core.cardView(1, expected.itemId)).data
            assertEquals(expected, actual, "card ${expected.itemId}")
        }
        core.close()
    }
}

class SampleWorkspaceTest {
    @Test
    fun listsTheWorkspacesAndItemsLikeTheTypeScriptHandlers() = runBlocking {
        val core = api(copySampleDataDir())
        val workspaces = assertIs<Result.Ok<WorkspaceList>>(core.listWorkspaces()).data
        val expected = Contract.decode(WorkspaceList.serializer(), goldenPayload("workspace-list"))
        assertEquals(assertIs<Result.Ok<WorkspaceList>>(expected).data, workspaces)

        val session = assertIs<Result.Ok<*>>(core.openWorkspace(1))
        assertTrue(session.data.toString().contains("readOnly=true"))
        val items = assertIs<Result.Ok<ItemList>>(core.listItems(1)).data
        val golden = Contract.decode(ItemList.serializer(), goldenPayload("items-list"))
        assertEquals(assertIs<Result.Ok<ItemList>>(golden).data, items)
        core.close()
    }

    @Test
    fun refusesADatabaseWithAnUnknownMigration() = runBlocking {
        val dir = copySampleDataDir()
        val file = File(dir, "workspaces/sample/workspace.db")
        writable(file).use {
            it.execute(null, "INSERT INTO _migrations (id, applied_at) VALUES ('9999_future.sql', 'x')", 0)
        }
        val before = sha256(file)
        val failure = assertIs<Result.Fail>(api(dir).openWorkspace(1))
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, failure.error.code)
        assertEquals(before, sha256(file))
    }

    @Test
    fun refusesADatabaseThatLacksAKnownMigration() = runBlocking {
        val dir = copySampleDataDir()
        writable(File(dir, "workspaces/sample/workspace.db")).use {
            it.execute(null, "DELETE FROM _migrations WHERE id = '0008_item_images.sql'", 0)
        }
        val failure = assertIs<Result.Fail>(api(dir).openWorkspace(1))
        assertEquals(ErrorCode.ARCHIVE_INCOMPATIBLE, failure.error.code)
    }

    @Test
    fun answersWorkspaceNotFoundForAnUnknownIdOrAMissingFolder() = runBlocking {
        val dir = copySampleDataDir()
        val core = api(dir)
        assertEquals(ErrorCode.WORKSPACE_NOT_FOUND, assertIs<Result.Fail>(core.openWorkspace(42)).error.code)
        File(dir, "workspaces/sample").deleteRecursively()
        assertEquals(ErrorCode.WORKSPACE_NOT_FOUND, assertIs<Result.Fail>(core.openWorkspace(1)).error.code)
        assertEquals(ErrorCode.WORKSPACE_NOT_FOUND, assertIs<Result.Fail>(core.listItems(1)).error.code)
        core.close()
    }

    @Test
    fun neverChangesTheDatabaseFiles() = runBlocking {
        val dir = copySampleDataDir()
        val files = listOf(File(dir, "app.db"), File(dir, "workspaces/sample/workspace.db"))
        val before = files.map(::sha256)
        val core = api(dir)
        core.listWorkspaces()
        core.openWorkspace(1)
        core.listItems(1)
        core.close()
        assertEquals(before, files.map(::sha256))
        files.forEach { file ->
            val wal = File(file.path + "-wal")
            assertTrue(!wal.exists() || wal.length() == 0L, "the WAL of ${file.name} must stay empty")
        }
    }
}

class SchemaTest {
    @Test
    fun migrationsBuildTheSameSchemaAsTheSampleDatabase() {
        val dir = copySampleDataDir()
        val fresh = File.createTempFile("fresh-", ".db").also { it.deleteOnExit() }
        val sql = "SELECT type, name, sql FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY type, name"
        writable(fresh).use { driver ->
            MigrationRunner(driver) { "2026-01-01T00:00:00.000Z" }.apply(GeneratedMigrations.workspace)
            val built = rows(driver, sql, 3)
            val sample = writable(File(dir, "workspaces/sample/workspace.db")).use { rows(it, sql, 3) }
            assertEquals(sample, built)
            assertEquals(GeneratedMigrations.workspace.map { it.id }, driver.appliedMigrationIds())
        }
    }

    @Test
    fun theSqlFilesDeclareTheColumnsOfTheRealTables() {
        val dir = copySampleDataDir()
        fun columns(driver: SqlDriver, table: String) =
            rows(driver, "SELECT name, type, \"notnull\", dflt_value, pk FROM pragma_table_info('$table')", 5)
                .map { listOf(it[0], it[1]?.uppercase(), it[2], it[3]?.replace("false", "0"), it[4]) }
        val declared = inMemory()
        WorkspaceDatabase.Schema.create(declared)
        val real = writable(File(dir, "workspaces/sample/workspace.db"))
        for (table in listOf(
            "material",
            "chunk",
            "topic",
            "generation_run",
            "item",
            "card_state",
            "review_log",
            "attempt",
        )) {
            assertEquals(columns(real, table), columns(declared, table), "table $table")
        }
        val declaredApp = inMemory()
        AppDatabase.Schema.create(declaredApp)
        val realApp = writable(File(dir, "app.db"))
        assertEquals(columns(realApp, "workspace"), columns(declaredApp, "workspace"))
        real.close()
        realApp.close()
    }
}

class EngineTest {
    @Test
    fun theSampleIsInWalModeAndSearchesWithFts5() {
        val dir = copySampleDataDir()
        val path = File(dir, "workspaces/sample/workspace.db").absolutePath
        val driver =
            BundledSqlDriver(
                BundledSQLiteDriver().open(path, SQLITE_OPEN_READONLY),
            )
        driver.use {
            assertEquals("wal", rows(it, "PRAGMA journal_mode", 1).single().single())
            val hits = rows(it, "SELECT COUNT(*) FROM chunk_fts WHERE chunk_fts MATCH 'photosynthesis'", 1)
            assertEquals("1", hits.single().single())
        }
    }

    @Test
    fun listsTenThousandItemsInUnderTwoSeconds() = runBlocking {
        val dir = copySampleDataDir()
        writable(File(dir, "workspaces/sample/workspace.db")).use { driver ->
            object : TransacterImpl(driver) {}.transaction {
                for (number in 1..10_000) {
                    driver.execute(
                        null,
                        "INSERT INTO item (run_id, kind, subtype, payload_json, status, topic_id, chunk_id, " +
                            "source_title, source_page, quote, origin, created_at) VALUES " +
                            "(1, 'card', 'qa', '{\"front\":\"Card $number\",\"back\":\"Answer $number\"}', " +
                            "'approved', 1, 1, 'Sample notes', 1, 'q', 'generated', '2026-03-10T15:00:00.000Z')",
                        0,
                    )
                }
            }
        }
        val core = api(dir)
        core.openWorkspace(1)
        val start = System.nanoTime()
        val items = assertIs<Result.Ok<ItemList>>(core.listItems(1)).data.items
        val milliseconds = (System.nanoTime() - start) / 1_000_000
        println("MIND_PERF desktop listed ${items.size} items in $milliseconds ms")
        assertTrue(items.size >= 10_000, "listed ${items.size}")
        assertTrue(milliseconds < 2_000, "listing took $milliseconds ms")
        core.close()
    }
}

class WriterLockFileTest {
    private fun lockText(pid: Long) =
        """{"app":"electron","pid":$pid,"startedAt":"2026-01-01T00:00:00.000Z","version":"0.10.0"}"""

    private fun allHashes(dir: File): Map<String, String> =
        dir.walkTopDown().filter { it.isFile }.associate { it.relativeTo(dir).path to sha256(it) }

    private fun deadPid(): Long = (4_000_000L downTo 1L).first { ProcessHandle.of(it).isEmpty }

    @Test
    fun aLockOfARunningProcessWarnsAndNothingIsWritten() = runBlocking {
        val dir = copySampleDataDir()
        File(dir, WRITER_LOCK_FILE).writeText(lockText(ProcessHandle.current().pid()))
        val before = allHashes(dir)
        val core = api(dir)
        val result = assertIs<Result.Ok<*>>(core.openWorkspace(1))
        assertEquals(listOf(FOLDER_NOT_CLAIMED, WRITER_ACTIVE), result.warnings)
        core.listItems(1)
        core.close()
        assertEquals(
            before.filterKeys { !it.endsWith("-shm") && !it.endsWith("-wal") },
            allHashes(dir).filterKeys {
                !it.endsWith("-shm") &&
                    !it.endsWith("-wal")
            },
        )
    }

    @Test
    fun aLockOfAProcessThatIsGoneIsIgnored() = runBlocking {
        val dir = copySampleDataDir()
        File(dir, WRITER_LOCK_FILE).writeText(lockText(deadPid()))
        val result = assertIs<Result.Ok<*>>(api(dir).openWorkspace(1))
        assertEquals(listOf(FOLDER_NOT_CLAIMED), result.warnings)
    }

    @Test
    fun withoutALockThereIsNoWarning() = runBlocking {
        val result = assertIs<Result.Ok<*>>(api(copySampleDataDir()).openWorkspace(1))
        assertEquals(listOf(FOLDER_NOT_CLAIMED), result.warnings)
    }
}
