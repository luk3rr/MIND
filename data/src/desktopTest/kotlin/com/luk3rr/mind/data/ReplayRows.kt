/*
 * Filename: ReplayRows.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLITE_DATA_FLOAT
import androidx.sqlite.SQLITE_DATA_INTEGER
import androidx.sqlite.SQLITE_DATA_NULL
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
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

private const val SQLITE_OPEN_READ = 1

/** Reads, from the database file a replay wrote, the rows a recorded step lists. */
internal object ReplayRows {
    /**
     * The rows a step recorded, read again from the database files a replay wrote. A shape that names a `kind` asks for
     * the rows of the practice, pre-test, notebook, topic or workspace scenarios.
     */
    fun read(dataDir: File, folder: String, shape: JsonElement): JsonElement {
        val kind = (shape as? JsonObject)?.get("kind")?.jsonPrimitive?.content
        if (kind == "workspaces") return WorkspaceRows.read(dataDir, shape.jsonObject)
        if (kind == "settings") return SettingsRows.read(dataDir)
        if (kind == "ingest") return IngestRows.read(dataDir, folder)
        if (kind == "analysis") return AnalysisRows.read(dataDir, folder)
        if (kind == "generation") return GenerationRows.read(dataDir, folder)
        if (kind == "chat") return ChatRows.read(dataDir, folder)
        val library = kind?.startsWith("library-") == true
        val review = kind == "review"
        return BundledSQLiteDriver().open(
            File(dataDir, "workspaces/$folder/workspace.db").absolutePath,
            SQLITE_OPEN_READ,
        ).use { connection ->
            when {
                library -> LibraryRows.read(connection, shape.jsonObject)

                review -> ReviewRows.read(connection)

                kind != null -> PracticeRows.read(connection, kind)

                shape is JsonArray -> query(connection, "SELECT key, value FROM meta ORDER BY key")

                "studySession" in shape.jsonObject -> sessionRows(connection)

                else -> itemRows(
                    connection,
                    shape.jsonObject.getValue("itemIds").jsonArray.map {
                        it.jsonPrimitive.content.toInt()
                    },
                )
            }
        }
    }

    private fun sessionRows(connection: SQLiteConnection): JsonObject = buildJsonObject {
        put(
            "studySession",
            query(
                connection,
                "SELECT id, started_at AS startedAt, ended_at AS endedAt, seconds, source, day, " +
                    "material_id AS materialId, topic_id AS topicId " +
                    "FROM live_study_session AS study_session ORDER BY id DESC LIMIT 5",
            ),
        )
    }

    private fun itemRows(connection: SQLiteConnection, ids: List<Int>): JsonObject {
        val list = ids.joinToString(",")
        return buildJsonObject {
            put("itemIds", JsonArray(ids.map { JsonPrimitive(it) }))
            put(
                "cardState",
                query(
                    connection,
                    "SELECT item_id AS itemId, fsrs_json AS fsrsJson, due, state, reps, lapses, " +
                        "updated_at AS updatedAt " +
                        "FROM live_card_state AS card_state WHERE item_id IN ($list) ORDER BY item_id",
                ),
            )
            put(
                "reviewLog",
                query(
                    connection,
                    "SELECT id, item_id AS itemId, rating, reviewed_at AS reviewedAt, " +
                        "previous_state_json AS previousStateJson, duration_ms AS durationMs, day " +
                        "FROM live_review_log AS review_log WHERE item_id IN ($list) ORDER BY id",
                ),
            )
            put(
                "reviewLogCount",
                query(
                    connection,
                    "SELECT COUNT(*) AS n FROM live_review_log AS review_log",
                ).first().jsonObject.getValue("n"),
            )
        }
    }

    internal fun query(connection: SQLiteConnection, sql: String): JsonArray =
        connection.prepare(sql).use { statement ->
            buildJsonArray {
                while (statement.step()) {
                    add(
                        buildJsonObject {
                            for (column in 0 until statement.getColumnCount()) {
                                if (statement.getColumnName(column) in columnsAfterFreeze) continue
                                put(
                                    statement.getColumnName(column),
                                    when (statement.getColumnType(column)) {
                                        SQLITE_DATA_NULL -> JsonNull
                                        SQLITE_DATA_INTEGER -> JsonPrimitive(statement.getLong(column))
                                        SQLITE_DATA_FLOAT -> JsonPrimitive(statement.getDouble(column))
                                        else -> JsonPrimitive(statement.getText(column))
                                    },
                                )
                            }
                        },
                    )
                }
            }
        }
}
