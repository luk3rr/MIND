/*
 * Filename: GenerationRows.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.File

private const val LAST_RUNS =
    "(SELECT id FROM live_generation_run WHERE id >= (SELECT MAX(id) - 1 FROM live_generation_run))"

/** The rows of a generation: the last two runs, their items, the topics and the jobs. */
internal object GenerationRows {
    fun read(dataDir: File, folder: String): JsonObject {
        val file = File(dataDir, "workspaces/$folder/workspace.db")
        return BundledSQLiteDriver().open(file.absolutePath, 1).use { connection ->
            buildJsonObject {
                put("kind", JsonPrimitive("generation"))
                put(
                    "run",
                    ReplayRows.query(
                        connection,
                        "SELECT * FROM live_generation_run AS generation_run WHERE id IN $LAST_RUNS ORDER BY id",
                    ),
                )
                put(
                    "item",
                    ReplayRows.query(
                        connection,
                        "SELECT * FROM live_item AS item WHERE run_id IN $LAST_RUNS ORDER BY id",
                    ),
                )
                put("topic", ReplayRows.query(connection, "SELECT * FROM live_topic AS topic ORDER BY id"))
                put(
                    "job",
                    ReplayRows.query(
                        connection,
                        "SELECT id, type, state, CASE state WHEN 'done' THEN progress END AS progress, " +
                            "error_code AS errorCode, error_detail AS errorDetail, created_at AS createdAt, " +
                            "started_at AS startedAt, finished_at AS finishedAt FROM job ORDER BY id",
                    ),
                )
            }
        }
    }
}
