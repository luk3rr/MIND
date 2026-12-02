/*
 * Filename: IngestRows.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

private val FOLDER_ID = Regex("files/[0-9a-f]{32}/")

/** The rows of an import: materials (with the folder of the stored file left out), jobs and chunks. */
internal object IngestRows {
    fun read(dataDir: File, folder: String): JsonObject {
        val file = File(dataDir, "workspaces/$folder/workspace.db")
        val connection = BundledSQLiteDriver().open(file.absolutePath, 1)
        try {
            return buildJsonObject {
                put("kind", JsonPrimitive("ingest"))
                put(
                    "material",
                    ReplayRows.query(
                        connection,
                        "SELECT id, title, kind, filename, stored_path AS storedPath, status, " +
                            "page_count AS pageCount, " +
                            "char_count AS charCount, ocr_confidence AS ocrConfidence, job_id AS jobId, " +
                            "error_code AS errorCode, error_detail AS errorDetail, source_url AS sourceUrl, " +
                            "created_at AS createdAt FROM material ORDER BY id",
                    ).let { rows -> buildJsonArray { rows.forEach { add(withoutFolderId(it)) } } },
                )
                put(
                    "job",
                    ReplayRows.query(
                        connection,
                        "SELECT id, type, state, progress, error_code AS errorCode, error_detail AS errorDetail, " +
                            "created_at AS createdAt, started_at AS startedAt, finished_at AS finishedAt " +
                            "FROM job ORDER BY id",
                    ),
                )
                put(
                    "chunks",
                    ReplayRows.query(
                        connection,
                        "SELECT id, material_id AS materialId, ordinal, page, section, text FROM chunk ORDER BY id",
                    ),
                )
            }
        } finally {
            connection.close()
        }
    }

    private fun withoutFolderId(row: JsonElement): JsonElement {
        val fields = row.jsonObject
        val path = fields.getValue("storedPath").jsonPrimitive.content
        return JsonObject(fields + ("storedPath" to JsonPrimitive(path.replace(FOLDER_ID, "files/<id>/"))))
    }
}
