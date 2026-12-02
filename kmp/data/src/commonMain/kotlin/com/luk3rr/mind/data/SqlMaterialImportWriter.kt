/*
 * Filename: SqlMaterialImportWriter.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.AnalysisWriter
import com.luk3rr.mind.core.store.MaterialImportWriter
import com.luk3rr.mind.core.store.StoredChunk

private const val INSERT_BATCH = 500
private val ENDED = setOf("done", "failed", "cancelled")

/** The writes of the analysis of a material, inside the transaction the store opens. */
internal class SqlAnalysisWriter(private val driver: SqlDriver) : AnalysisWriter {
    override fun setAnalysisJob(materialId: Int, jobId: Int) {
        driver.run(
            "UPDATE material SET analysis_job_id = ?, analyzed_at = NULL WHERE id = ?",
            listOf(jobId, materialId),
        )
    }

    override fun setChunkClass(chunkId: Int, role: String?, startsUnit: Boolean, unit: Int) {
        driver.run(
            "UPDATE chunk SET role = ?, starts_unit = ?, unit = ? WHERE id = ?",
            listOf(role, if (startsUnit) 1 else 0, unit, chunkId),
        )
    }

    override fun finishAnalysis(materialId: Int, subject: String?, at: String) {
        driver.run(
            "UPDATE material SET subject_inferred = ?, analyzed_at = ? WHERE id = ?",
            listOf(subject, at, materialId),
        )
    }
}

/** The writes of importing a material, inside the transaction the store opens. */
internal class SqlMaterialImportWriter(private val driver: SqlDriver) : MaterialImportWriter {
    private fun lastId(): Int = checkNotNull(driver.rows("SELECT last_insert_rowid()") { Columns(it).int() }.first())

    override fun insertJob(type: String, createdAt: String): Int {
        driver.run("INSERT INTO job (type, created_at) VALUES (?, ?)", listOf(type, createdAt))
        return lastId()
    }

    override fun setJobState(id: Int, state: String, at: String, errorCode: String?, errorDetail: String?) {
        val sets = mutableListOf("state = ?")
        val values = mutableListOf<Any?>(state)
        if (state == "running") {
            sets += "started_at = ?"
            values += at
        }
        if (state in ENDED) {
            sets += "finished_at = ?"
            values += at
        }
        if (state == "done") sets += "progress = 1"
        if (errorCode != null) {
            sets += "error_code = ?"
            values += errorCode
        }
        if (errorDetail != null) {
            sets += "error_detail = ?"
            values += errorDetail
        }
        driver.run("UPDATE job SET ${sets.joinToString(", ")} WHERE id = ?", values + id)
    }

    override fun setJobProgress(id: Int, progress: Double, message: String) {
        driver.run(
            "UPDATE job SET progress = ?, message = ? WHERE id = ?",
            listOf(progress.coerceIn(0.0, 1.0), message, id),
        )
    }

    override fun insertMaterial(
        title: String,
        kind: String,
        filename: String,
        storedPath: String,
        sourceUrl: String?,
        createdAt: String,
    ): Int {
        driver.run(
            "INSERT INTO material (title, kind, filename, stored_path, status, source_url, created_at) " +
                "VALUES (?, ?, ?, ?, 'queued', ?, ?)",
            listOf(title, kind, filename, storedPath, sourceUrl, createdAt),
        )
        return lastId()
    }

    override fun setMaterialTitle(id: Int, title: String) {
        driver.run("UPDATE material SET title = ? WHERE id = ?", listOf(title, id))
    }

    override fun setMaterialJob(id: Int, jobId: Int) {
        driver.run("UPDATE material SET job_id = ? WHERE id = ?", listOf(jobId, id))
    }

    override fun setMaterialStatus(id: Int, status: String, errorCode: String?, errorDetail: String?) {
        driver.run(
            "UPDATE material SET status = ?, error_code = ?, error_detail = ? WHERE id = ?",
            listOf(status, errorCode, errorDetail, id),
        )
    }

    override fun finishMaterial(
        id: Int,
        chunks: List<StoredChunk>,
        pageCount: Int?,
        ocrConfidence: Double?,
        notes: String?,
    ) {
        for (batch in chunks.chunked(INSERT_BATCH)) {
            driver.run(
                "INSERT INTO chunk (material_id, ordinal, page, section, text) VALUES " +
                    batch.joinToString(", ") { "(?, ?, ?, ?, ?)" },
                batch.flatMap { listOf(id, it.ordinal, it.page, it.section, it.text) },
            )
        }
        driver.run(
            "UPDATE material SET status = 'indexed', page_count = ?, char_count = ?, ocr_confidence = ?, " +
                "error_code = NULL, error_detail = ? WHERE id = ?",
            listOf(pageCount, chunks.sumOf { it.text.length }, ocrConfidence, notes, id),
        )
    }
}
