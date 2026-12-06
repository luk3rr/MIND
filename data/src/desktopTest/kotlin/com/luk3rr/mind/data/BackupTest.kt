/*
 * Filename: BackupTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceInfo
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val NOW = "2026-03-10T15:00:00.000Z"

private fun backupBytes(name: String): ByteArray = checkNotNull(
    BackupTest::class.java.getResourceAsStream("/parity/backup/files/$name"),
) { "missing $name" }.use { it.readBytes() }

private fun sourceOf(bytes: ByteArray) = object : ByteSource {
    private var at = 0

    override suspend fun read(buffer: ByteArray): Int {
        if (at >= bytes.size) return -1
        val count = minOf(buffer.size, bytes.size - at)
        bytes.copyInto(buffer, 0, at, at + count)
        at += count
        return count
    }

    override fun close() = Unit
}

private fun scalar(path: String, sql: String): Int = BundledSQLiteDriver().open(path, 1).use { connection ->
    connection.prepare(sql).use {
        it.step()
        it.getLong(0).toInt()
    }
}

private fun filesOf(folder: File, prefix: String = ""): List<String> =
    folder.listFiles().orEmpty().sortedBy { it.name }.flatMap {
        val relative = if (prefix.isEmpty()) it.name else "$prefix/${it.name}"
        if (it.isDirectory) filesOf(it, relative) else listOf(relative)
    }

/** Holds the backup of a workspace to what the fixtures record for the same archives. */
class BackupTest {
    private val vectors = Json.parseToJsonElement(fixtureText("backup/vectors.json")).jsonArray

    private fun folderOf(dir: File, id: Int): String =
        BundledSQLiteDriver().open(File(dir, "app.db").absolutePath, 1).use { connection ->
            connection.prepare("SELECT folder FROM workspace WHERE id = $id").use {
                it.step()
                it.getText(0)
            }
        }

    private fun run(vector: JsonObject) = runBlocking {
        val name = vector.getValue("name").jsonPrimitive.content
        val replay = ScenarioReplay(copyFixtureDataDir("review", "study"), "study")
        replay.start()
        try {
            val bytes = backupBytes(vector.getValue("file").jsonPrimitive.content)
            val first = replay.core.backup.import(sourceOf(bytes))
            val error = vector["error"]?.jsonObject
            if (error != null) {
                val fail = assertIs<Result.Fail>(first, name)
                assertEquals(error.getValue("code").jsonPrimitive.content, fail.error.code.name, "$name: code")
                assertEquals(error.getValue("message").jsonPrimitive.content, fail.error.message, "$name: message")
                return@runBlocking
            }
            val one = assertIs<Result.Ok<WorkspaceInfo>>(first, name).data
            val two = assertIs<Result.Ok<WorkspaceInfo>>(replay.core.backup.import(sourceOf(bytes)), name).data
            val wanted = vector.getValue("names").jsonArray.map { it.jsonPrimitive.content }
            assertEquals(wanted, listOf(one.name, two.name), "$name: names")
            replay.close()
            val folder = folderOf(replay.dir, one.id)
            val db = File(replay.dir, "workspaces/$folder/workspace.db").absolutePath
            val counts = vector.getValue("counts").jsonObject
            assertEquals(
                counts.getValue("items").jsonPrimitive.int,
                scalar(db, "SELECT COUNT(*) FROM item"),
                "$name: items",
            )
            assertEquals(
                counts.getValue("topics").jsonPrimitive.int,
                scalar(db, "SELECT COUNT(*) FROM topic"),
                "$name: topics",
            )
            assertEquals(
                counts.getValue("migrations").jsonPrimitive.int +
                    GeneratedMigrations.workspace.size - frozenMigrations.size,
                scalar(db, "SELECT COUNT(*) FROM _migrations"),
                "$name: migrations",
            )
            val files = vector.getValue("files").jsonArray.map { it.jsonPrimitive.content }
            assertEquals(files, filesOf(File(replay.dir, "workspaces/$folder/files")), "$name: files")
        } finally {
            replay.close()
        }
    }

    @Test
    fun everyArchiveIsImportedOrRefusedAsRecorded() {
        assertTrue(vectors.size >= 10)
        for (vector in vectors) run(vector.jsonObject)
    }

    @Test
    fun theNameOfTheFileIsTheRecordedOne() = runBlocking {
        val replay = ScenarioReplay(copyFixtureDataDir("review", "study"), "study")
        replay.start()
        try {
            replay.nowMs = java.time.Instant.parse(NOW).toEpochMilli()
            for (case in Json.parseToJsonElement(fixtureText("backup/names.json")).jsonArray) {
                val name = case.jsonObject.getValue("name").jsonPrimitive.content
                val created = assertIs<Result.Ok<WorkspaceInfo>>(
                    replay.core.workspaces.create(WorkspaceCreateInput(name)),
                ).data
                val file = assertIs<Result.Ok<String>>(replay.core.backup.fileName(created.id)).data
                assertEquals(case.jsonObject.getValue("file").jsonPrimitive.content, file, name)
            }
        } finally {
            replay.close()
        }
    }

    @Test
    fun aBackupWrittenHereIsImportedBackWithItsItemsAndPictures() = runBlocking {
        val replay = ScenarioReplay(copyFixtureDataDir("review", "study"), "study")
        replay.start()
        try {
            val out = ByteArrayOutputStream()
            val sink = object : ByteSink {
                override suspend fun write(bytes: ByteArray, length: Int) = out.write(bytes, 0, length)
            }
            assertIs<Result.Ok<*>>(replay.core.backup.export(1, sink))
            val copy = assertIs<Result.Ok<WorkspaceInfo>>(replay.core.backup.import(sourceOf(out.toByteArray()))).data
            assertEquals("Study workspace (importado)", copy.name)
            replay.close()
            val folder = folderOf(replay.dir, copy.id)
            assertEquals(
                filesOf(File(replay.dir, "workspaces/study/files")),
                filesOf(File(replay.dir, "workspaces/$folder/files")),
            )
            assertEquals(
                scalar(File(replay.dir, "workspaces/study/workspace.db").absolutePath, "SELECT COUNT(*) FROM item"),
                scalar(File(replay.dir, "workspaces/$folder/workspace.db").absolutePath, "SELECT COUNT(*) FROM item"),
            )
        } finally {
            replay.close()
        }
    }

    @Test
    fun theFoldersAndTagsOfTheMaterialsGoThroughABackupAndComeBack() = runBlocking {
        val dir = copyFixtureDataDir("review", "study")
        val source = File(dir, "workspaces/study/workspace.db")
        migrateFile(source)
        source.runSql(
            "INSERT INTO material_folder (name) VALUES ('Site')",
            "UPDATE material SET folder_id = (SELECT id FROM material_folder) " +
                "WHERE id = (SELECT min(id) FROM material)",
            "INSERT INTO material_tag (uid, material_id, title, created_at) SELECT uid || ':exam', id, 'Exam', " +
                "'2026-03-10T15:00:00.000Z' FROM material WHERE id = (SELECT min(id) FROM material)",
        )
        val replay = ScenarioReplay(dir, "study")
        replay.start()
        try {
            val out = ByteArrayOutputStream()
            val sink = object : ByteSink {
                override suspend fun write(bytes: ByteArray, length: Int) = out.write(bytes, 0, length)
            }
            assertIs<Result.Ok<*>>(replay.core.backup.export(1, sink))
            val copy = assertIs<Result.Ok<WorkspaceInfo>>(replay.core.backup.import(sourceOf(out.toByteArray()))).data
            replay.close()
            val database = File(replay.dir, "workspaces/${folderOf(replay.dir, copy.id)}/workspace.db")
            assertEquals(listOf("Site"), database.sqlTexts("SELECT name FROM live_material_folder"))
            assertEquals(listOf("Exam"), database.sqlTexts("SELECT title FROM live_material_tag"))
            assertEquals(
                listOf("Site"),
                database.sqlTexts("SELECT f.name FROM material m INNER JOIN material_folder f ON f.id = m.folder_id"),
            )
        } finally {
            replay.close()
        }
    }
}
