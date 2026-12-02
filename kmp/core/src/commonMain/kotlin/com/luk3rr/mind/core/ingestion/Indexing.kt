/*
 * Filename: ingestion/Indexing.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.jobs.JobFailure
import com.luk3rr.mind.core.jobs.JobRunner
import com.luk3rr.mind.core.store.StoredChunk
import com.luk3rr.mind.core.store.WorkspaceWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val MAX_TITLE = 255

/** Gets the text of a material, saying how far it is. */
internal typealias Source = suspend (note: (Double, String) -> Unit) -> Extraction

private class Progress(var last: Pair<Double, String>? = null)

/** The background job that reads a material and stores its chunks, or records why it could not. */
internal class Indexing(
    private val stores: OpenWorkspaces,
    private val jobs: JobRunner,
    private val onIndexed: suspend (workspaceId: Int, materialId: Int) -> Unit,
) {
    // One material at a time, in the order they were added, so their chunks are stored in that order.
    private val turn = Mutex()

    fun start(workspaceId: Int, materialId: Int, jobId: Int, source: Source) {
        jobs.launch(workspaceId, jobId) { turn.withLock { read(workspaceId, materialId, jobId, source) } }
    }

    private suspend fun read(workspaceId: Int, materialId: Int, jobId: Int, source: Source) {
        jobs.write(workspaceId) { setMaterialStatus(materialId, "importing", null, null) }
        val progress = Progress()
        try {
            // Away from the thread the jobs take turns on: a large file takes a while to read.
            val extraction = withContext(Dispatchers.Default) {
                source { value, text -> progress.last = value to text }
            }
            store(workspaceId, materialId, extraction)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
            // The material keeps what happened; the job only says so when the reader explained it.
            val known = failure as? ExtractionException
            val code = known?.code ?: ErrorCode.EXTRACTION_FAILED
            val detail = failure.message ?: failure::class.simpleName.orEmpty()
            whileItExists(workspaceId, materialId) {
                progress.last?.let { (value, text) -> setJobProgress(jobId, value, text) }
                setMaterialStatus(materialId, "failed", code.name, detail)
            }
            throw JobFailure(code, if (known != null) detail else "Falha inesperada ao ler o arquivo.", failure)
        }
        onIndexed(workspaceId, materialId)
    }

    private suspend fun store(workspaceId: Int, materialId: Int, extraction: Extraction) {
        val chunks = chunkSegments(extraction.segments).mapIndexed { index, draft ->
            StoredChunk(index, draft.page, draft.section, draft.text)
        }
        val notes = extraction.warnings.joinToString(" ").ifEmpty { null }
        val title = extraction.title?.trim()?.take(MAX_TITLE)?.ifEmpty { null }
        whileItExists(workspaceId, materialId) {
            finishMaterial(materialId, chunks, extraction.pageCount, extraction.ocrConfidence, notes)
            // Only a page names itself; a file keeps the name the person gave it.
            title?.let { setMaterialTitle(materialId, it) }
        }
    }

    /** Writes about a material, unless it was deleted while it was being read. */
    private suspend fun whileItExists(workspaceId: Int, materialId: Int, block: WorkspaceWriter.() -> Unit) {
        stores.writing(workspaceId) { store ->
            if (store.material(materialId) != null) store.write(block)
            Result.Ok(Unit)
        }
    }
}
