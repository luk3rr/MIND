/*
 * Filename: store/MaterialImportStore.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** The writes of importing a material: its row, the job that reads it and the chunks it ends in. */
interface MaterialImportWriter {
    /** Adds a job of the queue (state `queued`) and returns its id. */
    fun insertJob(type: String, createdAt: String): Int = error("not supported here")

    /**
     * Moves a job on: `running` sets when it started; `done`, `failed` and `cancelled` set when it ended, and `done`
     * also sets the progress to 1.
     */
    fun setJobState(id: Int, state: String, at: String, errorCode: String? = null, errorDetail: String? = null): Unit =
        error("not supported here")

    /** Sets how far a job is, from 0 to 1, and what it is doing. */
    fun setJobProgress(id: Int, progress: Double, message: String): Unit = error("not supported here")

    /** Adds a material waiting to be read and returns its id. */
    fun insertMaterial(
        title: String,
        kind: String,
        filename: String,
        storedPath: String,
        sourceUrl: String?,
        createdAt: String,
    ): Int = error("not supported here")

    /** Gives a material the title its content carries. */
    fun setMaterialTitle(id: Int, title: String): Unit = error("not supported here")

    fun setMaterialJob(id: Int, jobId: Int): Unit = error("not supported here")

    fun setMaterialStatus(id: Int, status: String, errorCode: String?, errorDetail: String?): Unit =
        error("not supported here")

    /** Stores the chunks of a material and marks it indexed, all in this transaction. */
    fun finishMaterial(
        id: Int,
        chunks: List<StoredChunk>,
        pageCount: Int?,
        ocrConfidence: Double?,
        notes: String?,
    ): Unit = error("not supported here")
}

/** The writes of the analysis of a material. */
interface AnalysisWriter {
    /** Points the material at the job that analyzes it and forgets the end of the previous analysis. */
    fun setAnalysisJob(materialId: Int, jobId: Int): Unit = error("not supported here")

    /** Sets what a chunk is once the whole analysis is in. */
    fun setChunkClass(chunkId: Int, role: String?, startsUnit: Boolean, unit: Int): Unit = error("not supported here")

    /** Records the end of an analysis and the subject it found. */
    fun finishAnalysis(materialId: Int, subject: String?, at: String): Unit = error("not supported here")
}

/** A chunk to store: its place in the material and its text. */
data class StoredChunk(val ordinal: Int, val page: Int?, val section: String?, val text: String)
