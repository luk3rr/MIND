/*
 * Filename: PracticeRows.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

private const val SQLITE_OPEN_READ = 1

private fun count(connection: SQLiteConnection, table: String): JsonElement =
    ReplayRows.query(connection, "SELECT COUNT(*) AS n FROM $table").first().jsonObject.getValue("n")

/** The rows of `workspace.db` that the practice, pre-test, notebook and topic scenarios record. */
internal object PracticeRows {
    fun read(connection: SQLiteConnection, kind: String): JsonObject = buildJsonObject {
        put("kind", JsonPrimitive(kind))
        when (kind) {
            "practice" -> practice(connection)
            "pretest" -> pretest(connection)
            "notebook" -> notebook(connection)
            "topics" -> topics(connection)
            else -> error("unknown kind of rows: $kind")
        }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.practice(connection: SQLiteConnection) {
        put(
            "attempts",
            ReplayRows.query(
                connection,
                "SELECT id, item_id AS itemId, answer, correct, seconds, answered_at AS answeredAt, day, " +
                    "confidence, release_at AS releaseAt, seen_at AS seenAt FROM attempt ORDER BY id DESC LIMIT 6",
            ),
        )
        put("attemptCount", count(connection, "attempt"))
        put("pretestCount", count(connection, "pretest_attempt"))
        put(
            "meta",
            ReplayRows.query(
                connection,
                "SELECT key, value FROM meta WHERE key LIKE 'practice.%' OR key = 'study.interleave' ORDER BY key",
            ),
        )
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.pretest(connection: SQLiteConnection) {
        put(
            "pretest",
            ReplayRows.query(
                connection,
                "SELECT id, item_id AS itemId, round_id AS roundId, answer, correct, confidence, seconds, " +
                    "answered_at AS answeredAt, day FROM pretest_attempt ORDER BY id",
            ),
        )
        put("attemptCount", count(connection, "attempt"))
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.notebook(connection: SQLiteConnection) {
        put(
            "cards",
            ReplayRows.query(
                connection,
                "SELECT id, run_id AS runId, kind, subtype, payload_json AS payloadJson, status, " +
                    "topic_id AS topicId, chunk_id AS chunkId, source_title AS sourceTitle, " +
                    "source_page AS sourcePage, quote, origin, origin_item_id AS originItemId, " +
                    "created_at AS createdAt, approved_at AS approvedAt " +
                    "FROM live_item AS item WHERE origin = 'error_note' " +
                    "ORDER BY id",
            ),
        )
        put(
            "runs",
            ReplayRows.query(
                connection,
                "SELECT id, kind, subtype, material_id AS materialId, model, requested, status, " +
                    "finished_at AS finishedAt " +
                    "FROM live_generation_run AS generation_run WHERE kind = 'notebook' ORDER BY id",
            ),
        )
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.topics(connection: SQLiteConnection) {
        put("topics", ReplayRows.query(connection, "SELECT id, name FROM live_topic AS topic ORDER BY id"))
        put(
            "itemTopics",
            ReplayRows.query(
                connection,
                "SELECT topic_id AS topicId, COUNT(*) AS items " +
                    "FROM live_item AS item GROUP BY topic_id ORDER BY topic_id",
            ),
        )
    }
}

/** The registry, the folders and the schema of a created workspace, as the workspace scenarios record them. */
internal object WorkspaceRows {
    fun read(dataDir: File, shape: JsonObject): JsonElement {
        val schemaOf = shape.getValue("schemaOf").takeIf { it != JsonNull }?.jsonPrimitive?.content?.toInt()
        return BundledSQLiteDriver().open(File(dataDir, "app.db").absolutePath, SQLITE_OPEN_READ).use { app ->
            buildJsonObject {
                put("kind", JsonPrimitive("workspaces"))
                put(
                    "workspaces",
                    ReplayRows.query(
                        app,
                        "SELECT id, name, name_key AS nameKey, created_at AS createdAt FROM workspace ORDER BY id",
                    ),
                )
                put("folders", JsonPrimitive(File(dataDir, "workspaces").list().orEmpty().size))
                put("schemaOf", schemaOf?.let { JsonPrimitive(it) } ?: JsonNull)
                put("schema", schemaOf?.let { schema(app, dataDir, it) } ?: JsonNull)
            }
        }
    }

    private fun schema(app: SQLiteConnection, dataDir: File, id: Int): JsonElement {
        val folder = ReplayRows.query(app, "SELECT folder FROM workspace WHERE id = $id")
            .firstOrNull()?.jsonObject?.getValue("folder")?.jsonPrimitive?.content ?: return JsonNull
        return BundledSQLiteDriver().open(
            File(dataDir, "workspaces/$folder/workspace.db").absolutePath,
            SQLITE_OPEN_READ,
        ).use { created ->
            buildJsonObject {
                put(
                    "objects",
                    ReplayRows.query(
                        created,
                        "SELECT type, name FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' " +
                            "AND name NOT IN (${objectsAfterFreeze().joinToString { "'$it'" }}) ORDER BY type, name",
                    ),
                )
                put(
                    "migrations",
                    ReplayRows.query(
                        created,
                        "SELECT id FROM _migrations WHERE id <= '${frozenMigrations.last().id}' ORDER BY id",
                    ),
                )
                put(
                    "hasFiles",
                    JsonPrimitive(File(dataDir, "workspaces/$folder").list().orEmpty().contains("files")),
                )
            }
        }
    }
}
