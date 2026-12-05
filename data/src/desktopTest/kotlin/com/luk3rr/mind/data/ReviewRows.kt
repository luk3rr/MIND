/*
 * Filename: ReviewRows.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLiteConnection
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** The rows of `workspace.db` that the review scenarios record: the seeded items and runs, and the topics. */
internal object ReviewRows {
    fun read(connection: SQLiteConnection): JsonObject = buildJsonObject {
        put("kind", JsonPrimitive("review"))
        put(
            "items",
            ReplayRows.query(
                connection,
                "SELECT id, run_id AS runId, kind, subtype, status, edited, topic_id AS topicId, " +
                    "approved_at AS approvedAt, payload_json AS payloadJson, chunk_id AS chunkId, " +
                    "source_title AS sourceTitle, source_page AS sourcePage, quote, origin FROM live_item AS item " +
                    "WHERE run_id IN (SELECT id FROM live_generation_run AS generation_run WHERE id >= 5) ORDER BY id",
            ),
        )
        put(
            "runs",
            ReplayRows.query(
                connection,
                "SELECT id, kind, subtype, material_id AS materialId, model, status, approved, " +
                    "approved_unedited AS approvedUnedited, discarded_review AS discardedReview " +
                    "FROM live_generation_run AS generation_run WHERE id >= 5 ORDER BY id",
            ),
        )
        put("topics", ReplayRows.query(connection, "SELECT id, name FROM live_topic AS topic ORDER BY id"))
        put(
            "images",
            ReplayRows.query(
                connection,
                "SELECT hash, ext, mime, bytes, width, height, animated FROM live_image AS image ORDER BY hash",
            ),
        )
    }
}
