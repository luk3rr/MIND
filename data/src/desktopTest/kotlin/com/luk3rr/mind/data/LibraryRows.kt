/*
 * Filename: LibraryRows.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLiteConnection
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The rows of `workspace.db` that the library scenarios record. */
internal object LibraryRows {
    fun read(connection: SQLiteConnection, shape: JsonObject): JsonObject {
        val kind = shape.getValue("kind").jsonPrimitive.content
        return buildJsonObject {
            put("kind", JsonPrimitive(kind))
            when (kind) {
                "library-materials" -> materials(connection)
                "library-chunks" -> chunks(connection, shape.getValue("materialId").jsonPrimitive.content.toInt())
                else -> error("unknown kind of rows: $kind")
            }
        }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.materials(connection: SQLiteConnection) {
        put(
            "material",
            ReplayRows.query(
                connection,
                "SELECT id, title, subject_user AS subjectUser, subject_inferred AS subjectInferred, " +
                    "analyzed_at AS analyzedAt FROM live_material AS material ORDER BY id",
            ),
        )
        put("chunkCount", count(connection, "live_chunk"))
        put(
            "sourceTitles",
            ReplayRows.query(
                connection,
                "SELECT id, source_title AS sourceTitle FROM live_item AS item ORDER BY id LIMIT 8",
            ),
        )
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.chunks(connection: SQLiteConnection, materialId: Int) {
        put(
            "materialId",
            JsonPrimitive(materialId),
        )
        put(
            "chunks",
            ReplayRows.query(
                connection,
                "SELECT id, ordinal, role, starts_unit AS startsUnit, unit FROM live_chunk AS chunk " +
                    "WHERE material_id = $materialId ORDER BY ordinal",
            ),
        )
    }

    private fun count(connection: SQLiteConnection, table: String): JsonElement =
        ReplayRows.query(connection, "SELECT COUNT(*) AS n FROM $table").first().let {
            (it as JsonObject).getValue("n")
        }
}
