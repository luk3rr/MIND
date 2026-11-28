/*
 * Filename: ReplayRows.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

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
    /** The rows a step recorded, read again from the database file the replay wrote. */
    fun read(file: File, shape: JsonElement): JsonElement {
        val connection = BundledSQLiteDriver().open(
            file.absolutePath,
            SQLITE_OPEN_READ,
        )
        try {
            return when {
                shape is JsonArray -> query(connection, "SELECT key, value FROM meta ORDER BY key")

                "studySession" in shape.jsonObject -> sessionRows(connection)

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

    private fun sessionRows(connection: SQLiteConnection): JsonObject = buildJsonObject {
        put(
            "studySession",
            query(
                connection,
                "SELECT id, started_at AS startedAt, ended_at AS endedAt, seconds, source, day, " +
                    "material_id AS materialId, topic_id AS topicId FROM study_session ORDER BY id DESC LIMIT 5",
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

    private fun query(connection: SQLiteConnection, sql: String): JsonArray = connection.prepare(sql).use { statement ->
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
}
