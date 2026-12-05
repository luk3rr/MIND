/*
 * Filename: AnalysisRows.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.File

/** The rows of an analysis: the new materials, the jobs and what each chunk was said to be. */
internal object AnalysisRows {
    fun read(dataDir: File, folder: String): JsonObject {
        val file = File(dataDir, "workspaces/$folder/workspace.db")
        return BundledSQLiteDriver().open(file.absolutePath, 1).use { connection ->
            buildJsonObject {
                put("kind", JsonPrimitive("analysis"))
                put(
                    "material",
                    ReplayRows.query(
                        connection,
                        "SELECT id, status, analyzed_at AS analyzedAt, analysis_job_id AS analysisJobId, " +
                            "subject_inferred AS subjectInferred " +
                            "FROM live_material AS material WHERE id >= 10 ORDER BY id",
                    ),
                )
                put(
                    "job",
                    ReplayRows.query(
                        connection,
                        "SELECT id, type, state, CASE state WHEN 'done' THEN progress END AS progress, " +
                            "error_code AS errorCode, error_detail AS errorDetail, created_at AS createdAt, " +
                            "started_at AS startedAt, finished_at AS finishedAt FROM job ORDER BY id",
                    ),
                )
                put(
                    "chunks",
                    ReplayRows.query(
                        connection,
                        "SELECT material_id AS materialId, ordinal, role, starts_unit AS startsUnit, unit " +
                            "FROM live_chunk AS chunk WHERE material_id >= 10 ORDER BY id",
                    ),
                )
            }
        }
    }
}
