/*
 * Filename: ImportingTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.luk3rr.mind.core.ImportFile
import com.luk3rr.mind.core.contract.ImportCommitInput
import com.luk3rr.mind.core.contract.ImportOutcome
import com.luk3rr.mind.core.contract.ImportPreview
import com.luk3rr.mind.core.contract.ImportRowsInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.RowFilter
import com.luk3rr.mind.core.contract.RowPage
import com.luk3rr.mind.core.importing.ImportKind
import com.luk3rr.mind.core.importing.TemplateFormat
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val output = Json {
    explicitNulls = true
    encodeDefaults = true
}

private fun fileBytes(name: String): ByteArray = checkNotNull(
    ImportingTest::class.java.getResourceAsStream("/parity/importing/files/$name"),
) { "missing $name" }.use { it.readBytes() }

private fun without(json: JsonObject, key: String) = JsonObject(json - key)

private fun rowsOf(dir: File, sql: String): JsonElement {
    val connection = BundledSQLiteDriver().open(File(dir, "workspaces/study/workspace.db").absolutePath, 1)
    try {
        return ReplayRows.query(connection, sql)
    } finally {
        connection.close()
    }
}

/** Holds the import of spreadsheets to what the TypeScript core says about each file the fixtures hold. */
class ImportingTest {
    private val vectors = Json.parseToJsonElement(fixtureText("importing/vectors.json")).jsonArray

    @Suppress("LongMethod")
    private fun run(vector: JsonObject) = runBlocking {
        val name = vector.getValue("name").jsonPrimitive.content
        val replay = ScenarioReplay(copyFixtureDataDir("review", "study"), "study")
        replay.start()
        try {
            val kind = if (vector.getValue("kind").jsonPrimitive.content ==
                "card"
            ) {
                ImportKind.CARD
            } else {
                ImportKind.QUESTION
            }
            val fileName = vector.getValue("file").jsonPrimitive.content
            val answer = replay.core.imports.preview(ImportFile(1, kind, fileName, fileBytes(fileName)))
            val error = vector["error"]?.jsonObject
            if (error != null) {
                val fail = answer as? Result.Fail
                assertEquals(error.getValue("code").jsonPrimitive.content, fail?.error?.code?.name, "$name: code")
                assertEquals(error.getValue("message").jsonPrimitive.content, fail?.error?.message, "$name: message")
                return@runBlocking
            }
            val preview = (answer as Result.Ok<ImportPreview>).data
            val shown = output.encodeToJsonElement(ImportPreview.serializer(), preview).jsonObject
            assertEquals(null, jsonDifference(vector.getValue("preview"), without(shown, "token")), "$name: preview")
            val all = (
                replay.core.imports.previewRows(
                    ImportRowsInput(1, preview.token, RowFilter.ALL, 0, 500),
                ) as Result.Ok<RowPage>
                ).data
            assertEquals(
                null,
                jsonDifference(vector.getValue("all"), output.encodeToJsonElement(RowPage.serializer(), all)),
                "$name: rows",
            )
            val page = (
                replay.core.imports.previewRows(
                    ImportRowsInput(1, preview.token, RowFilter.VALID, 500, 100),
                ) as Result.Ok<RowPage>
                ).data
            assertEquals(
                null,
                jsonDifference(vector.getValue("validPage"), output.encodeToJsonElement(RowPage.serializer(), page)),
                "$name: page",
            )
            val include = vector.getValue("include").jsonArray.map { it.jsonPrimitive.content.toInt() }
            val committed = replay.core.imports.commit(ImportCommitInput(1, preview.token, include))
            val outcome = (committed as Result.Ok<ImportOutcome>).data
            assertEquals(
                null,
                jsonDifference(
                    vector.getValue("outcome"),
                    output.encodeToJsonElement(ImportOutcome.serializer(), outcome),
                ),
                "$name: outcome",
            )
            replay.close()
            assertEquals(
                null,
                jsonDifference(
                    vector.getValue("items"),
                    rowsOf(
                        replay.dir,
                        "SELECT id, kind, subtype, status, topic_id AS topicId, origin, chunk_id AS chunkId, " +
                            "payload_json AS payloadJson FROM item WHERE origin = 'import' ORDER BY id",
                    ),
                ),
                "$name: items",
            )
            assertEquals(
                null,
                jsonDifference(vector.getValue("topics"), rowsOf(replay.dir, "SELECT id, name FROM topic ORDER BY id")),
                "$name: topics",
            )
            val images = rowsOf(replay.dir, "SELECT COUNT(*) AS n FROM image").jsonArray.single().jsonObject
            assertEquals(
                vector.getValue("images").jsonObject.getValue("n").jsonPrimitive.content,
                images.getValue("n").jsonPrimitive.content,
                "$name: images",
            )
        } finally {
            replay.close()
        }
    }

    @Test
    fun everyFileGivesTheSamePreviewPagingAndCommitAsTheTypeScriptCore() {
        assertTrue(vectors.size >= 20)
        for (vector in vectors) run(vector.jsonObject)
    }

    @Test
    fun theTemplatesKeepTheTextOfTheTypeScriptOnes() {
        for (kind in listOf("cards" to ImportKind.CARD, "questions" to ImportKind.QUESTION)) {
            val core = ScenarioReplay(copyFixtureDataDir("review", "study"), "study").core
            val csv = core.imports.template(kind.second, TemplateFormat.CSV).decodeToString()
            assertEquals(fileBytes("template-${kind.first}.csv").decodeToString(), csv, kind.first)
            // The file the Electron code must read back: see `scripts/parity/reopen.ts`.
            val target =
                File(checkNotNull(System.getProperty("mind.reopenDir")) { "mind.reopenDir is not set" }, "import-files")
            target.mkdirs()
            File(
                target,
                "template-${kind.first}.xlsx",
            ).writeBytes(core.imports.template(kind.second, TemplateFormat.XLSX))
        }
    }

    @Test
    fun aTemplateWrittenHereReadsBackAsTheExamplesItHolds() {
        val core = ScenarioReplay(copyFixtureDataDir("review", "study"), "study").core
        for (kind in listOf(ImportKind.CARD, ImportKind.QUESTION)) {
            val bytes = core.imports.template(kind, TemplateFormat.XLSX)
            val read = JvmImportFormats.readXlsx(bytes)
            assertEquals("subtipo", read.first().first())
            assertEquals(2, read.size - 1)
        }
    }
}
