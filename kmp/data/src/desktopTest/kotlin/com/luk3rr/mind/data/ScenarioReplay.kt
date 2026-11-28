/*
 * Filename: ScenarioReplay.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLITE_DATA_INTEGER
import androidx.sqlite.SQLITE_DATA_NULL
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.contract.Contract
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyNextInput
import com.luk3rr.mind.core.contract.StudyNextOutput
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudySaveSettingsInput
import com.luk3rr.mind.core.contract.StudySettingsInfo
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.StudyUndoOutput
import com.luk3rr.mind.core.contract.TodayStudy
import com.luk3rr.mind.core.contract.TodaySummary
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.KnownMigrations
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.Instant

private const val SQLITE_OPEN_READ = 1

private val KNOWN_MIGRATIONS =
    KnownMigrations(
        app = GeneratedMigrations.app.map { it.id },
        workspace = GeneratedMigrations.workspace.map { it.id },
    )

private val outputJson =
    Json {
        explicitNulls = true
        encodeDefaults = true
    }

/** What a call answered, in the shape the scenario files record it. */
data class Answer(val ok: Boolean, val output: JsonElement?, val code: String?, val message: String?)

/**
 * Replays the calls the TypeScript core recorded (the files of `fixtures/parity/study`) against the multiplatform core
 * over a copy of the frozen workspace, moving the clock and the time zone like the scenario did.
 */
class ScenarioReplay(val dir: File, private val workspaceFolder: String) {
    private var nowMs = 0L
    private var tz = 0
    private val core = DefaultCoreApi(BundledStoreFactory(), dir.absolutePath, KNOWN_MIGRATIONS, { tz }) { nowMs }

    /** Opens the workspace and claims the folder, as the person does the first time. */
    suspend fun start() {
        File(dir, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
        check(core.openWorkspace(1) is Result.Ok) { "the workspace does not open" }
    }

    fun close() = core.close()

    /** The channels this unit of the app implements; a step on another one is skipped by the caller. */
    fun implements(channel: String): Boolean = channel in IMPLEMENTED

    suspend fun run(step: JsonObject): Answer {
        nowMs = Instant.parse(step.getValue("at").jsonPrimitive.content).toEpochMilli()
        tz = step.getValue("tzOffset").jsonPrimitive.content.toInt()
        val input = step.getValue("input").jsonObject
        return when (val channel = step.getValue("channel").jsonPrimitive.content) {
            "study:today" -> call(StudyTodayInput.serializer(), TodayStudy.serializer(), input) { core.study.today(it) }

            "study:next" -> call(StudyNextInput.serializer(), StudyNextOutput.serializer(), input) {
                core.study.next(it)
            }

            "today:summary" ->
                call(WorkspaceOnlyInput.serializer(), TodaySummary.serializer(), input) { core.study.summary(it) }

            "study:rate" -> call(StudyRateInput.serializer(), EmptyOutput.serializer(), input) { core.study.rate(it) }

            "study:undo" -> call(WorkspaceOnlyInput.serializer(), StudyUndoOutput.serializer(), input) {
                core.study.undo(it)
            }

            "study:saveSettings" ->
                call(StudySaveSettingsInput.serializer(), StudySettingsInfo.serializer(), input) {
                    core.study.saveSettings(it)
                }

            else -> error("not implemented yet: $channel")
        }
    }

    private suspend fun <I, O> call(
        inSerializer: KSerializer<I>,
        outSerializer: KSerializer<O>,
        input: JsonObject,
        use: suspend (I) -> Result<O>,
    ): Answer {
        val decoded = Contract.decode(inSerializer, input.toString())
        val result = if (decoded is Result.Ok) use(decoded.data) else decoded as Result.Fail
        return when (result) {
            is Result.Ok -> Answer(true, outputJson.encodeToJsonElement(outSerializer, result.data), null, null)
            is Result.Fail -> Answer(false, null, result.error.code.name, result.error.message)
        }
    }

    /** The rows a step recorded, read again from the database file the replay wrote. */
    fun rows(shape: JsonElement): JsonElement {
        val connection = BundledSQLiteDriver().open(
            File(dir, "workspaces/$workspaceFolder/workspace.db").absolutePath,
            SQLITE_OPEN_READ,
        )
        try {
            return when (shape) {
                is JsonArray -> query(connection, "SELECT key, value FROM meta ORDER BY key")

                else -> itemRows(
                    connection,
                    shape.jsonObject.getValue("itemIds").jsonArray.map {
                        it.jsonPrimitive.content.toInt()
                    },
                )
            }
        } finally {
            connection.close()
        }
    }

    private fun itemRows(connection: androidx.sqlite.SQLiteConnection, ids: List<Int>): JsonObject {
        val list = ids.joinToString(",")
        return buildJsonObject {
            put("itemIds", JsonArray(ids.map { JsonPrimitive(it) }))
            put(
                "cardState",
                query(
                    connection,
                    "SELECT item_id AS itemId, fsrs_json AS fsrsJson, due, state, reps, lapses, " +
                        "updated_at AS updatedAt " +
                        "FROM card_state WHERE item_id IN ($list) ORDER BY item_id",
                ),
            )
            put(
                "reviewLog",
                query(
                    connection,
                    "SELECT id, item_id AS itemId, rating, reviewed_at AS reviewedAt, " +
                        "previous_state_json AS previousStateJson, duration_ms AS durationMs, day " +
                        "FROM review_log WHERE item_id IN ($list) ORDER BY id",
                ),
            )
            put(
                "reviewLogCount",
                query(connection, "SELECT COUNT(*) AS n FROM review_log").first().jsonObject.getValue("n"),
            )
        }
    }

    private fun query(connection: androidx.sqlite.SQLiteConnection, sql: String): JsonArray =
        connection.prepare(sql).use { statement ->
            buildJsonArray {
                while (statement.step()) {
                    add(
                        buildJsonObject {
                            for (column in 0 until statement.getColumnCount()) {
                                put(
                                    statement.getColumnName(column),
                                    when (statement.getColumnType(column)) {
                                        SQLITE_DATA_NULL -> JsonNull
                                        SQLITE_DATA_INTEGER -> JsonPrimitive(statement.getLong(column))
                                        else -> JsonPrimitive(statement.getText(column))
                                    },
                                )
                            }
                        },
                    )
                }
            }
        }

    private companion object {
        val IMPLEMENTED =
            setOf("study:rate", "study:undo", "study:saveSettings", "study:today", "study:next", "today:summary")
    }
}
