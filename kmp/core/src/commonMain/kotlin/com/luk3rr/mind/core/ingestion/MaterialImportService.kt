/*
 * Filename: ingestion/MaterialImportService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.MaterialFileError
import com.luk3rr.mind.core.contract.MaterialImportOutput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.library.viewOf
import com.luk3rr.mind.core.store.StoredChunk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val MAX_FILENAME = 120
private const val BYTES_PER_MB = 1024L * 1024L
const val DEFAULT_MAX_UPLOAD_MB = 200L
private val UNSAFE = Regex("[^\\p{L}\\p{N}_.\\- ]+")
private val EDGES = Regex("^[ .]+|[ .]+$")
private const val SUPPORTED_MESSAGE = "Use PDF, Word (.docx), Markdown ou texto."
private val KINDS = mapOf(
    ".pdf" to "pdf",
    ".md" to "text",
    ".markdown" to "text",
    ".txt" to "text",
    ".docx" to "docx",
)

/** A file the person chose to add as a material: the name it has and its bytes. */
class MaterialFile(val name: String, val bytes: ByteArray)

/** Reads the text of the kinds of file the platform can read beyond plain text (PDF, Word). */
interface MaterialExtractor {
    fun supports(kind: String): Boolean

    suspend fun extract(kind: String, bytes: ByteArray, progress: (Double, String) -> Unit): Extraction
}

/** Keeps only a safe base name; never trusts a path sent by the client. */
internal fun sanitizeFilename(raw: String): String {
    val name = raw.replace('\\', '/').trimEnd('/').substringAfterLast('/')
    val dot = name.lastIndexOf('.')
    val stem = if (dot > 0) name.substring(0, dot) else name
    val suffix = if (dot > 0) name.substring(dot + 1) else ""
    val cleaned = stem.replace(UNSAFE, "_").replace(EDGES, "").take(MAX_FILENAME)
    val base = cleaned.ifEmpty { "material" }
    return if (suffix.isNotEmpty()) "$base.${suffix.lowercase()}" else base
}

private fun extensionOf(filename: String): String {
    val dot = filename.lastIndexOf('.')
    return if (dot > 0) filename.substring(dot) else ""
}

/** Adds the files the person chooses as materials: stores each one, then reads it in the background. */
@Suppress("LongParameterList") // the ports of the files, the clock and the hooks of what comes after
internal class MaterialImportService(
    private val stores: OpenWorkspaces,
    private val nowMs: Clock,
    private val ids: IdSource,
    private val writeFile: suspend (workspaceId: Int, storedPath: String, bytes: ByteArray) -> Unit,
    private val scope: CoroutineScope,
    private val extractor: MaterialExtractor? = null,
    private val maxUploadMb: Long = DEFAULT_MAX_UPLOAD_MB,
    private val onIndexed: suspend (workspaceId: Int, materialId: Int) -> Unit = { _, _ -> },
) {
    private val running = mutableListOf<Job>()

    /** Waits until every reading that was started has ended. */
    suspend fun awaitIdle() {
        while (true) {
            val pending = synchronized(running) { running.filter { it.isActive } }
            if (pending.isEmpty()) return
            pending.forEach { it.join() }
        }
    }

    suspend fun import(workspaceId: Int, files: List<MaterialFile>): Result<MaterialImportOutput> {
        val views = mutableListOf<MaterialView>()
        val errors = mutableListOf<MaterialFileError>()
        for (file in files) {
            when (val queued = queue(workspaceId, file)) {
                is Result.Ok -> views += queued.data
                is Result.Fail -> errors += MaterialFileError(sanitizeName(file.name), queued.error.message)
            }
        }
        return Result.Ok(MaterialImportOutput(views, errors))
    }

    private fun sanitizeName(raw: String) = raw.replace('\\', '/').trimEnd('/').substringAfterLast('/')

    private fun refuse(message: String) = com.luk3rr.mind.core.contract.fail(ErrorCode.UNSUPPORTED_FILE, message)

    private suspend fun queue(workspaceId: Int, file: MaterialFile): Result<MaterialView> {
        val filename = sanitizeFilename(file.name)
        val suffix = extensionOf(filename)
        val kind = KINDS[suffix]
        val problem = when {
            kind == null -> "Formato '${suffix.ifEmpty { "sem extensão" }}' não suportado. $SUPPORTED_MESSAGE"

            kind != "text" && extractor?.supports(kind) != true ->
                "Ainda não é possível importar esse formato neste app. Use Markdown ou texto."

            file.bytes.size > maxUploadMb * BYTES_PER_MB -> "O arquivo passa do limite de $maxUploadMb MB."

            else -> null
        }
        if (problem != null || kind == null) return refuse(problem.orEmpty())
        val storedPath = "files/${ids.newId().replace("-", "")}/$filename"
        writeFile(workspaceId, storedPath, file.bytes)
        val created = stores.writing(workspaceId) { store ->
            val at = Iso.format(nowMs())
            val title = if (extensionOf(
                    filename,
                ).isEmpty()
            ) {
                filename
            } else {
                filename.substring(0, filename.lastIndexOf('.'))
            }
            var ids = 0 to 0
            store.write {
                val material = insertMaterial(title, kind, filename, storedPath, null, at)
                val job = insertJob("import", at)
                setMaterialJob(material, job)
                ids = material to job
            }
            Result.Ok(ids)
        }
        val (materialId, jobId) = (created as? Result.Ok)?.data ?: return created as Result.Fail
        val view = stores.reading(workspaceId) { Result.Ok(store(it, materialId)) }
        val job = scope.launch { work(workspaceId, materialId, jobId, kind, file.bytes, filename) }
        synchronized(running) {
            running.removeAll { !it.isActive }
            running += job
        }
        return view
    }

    private suspend fun store(store: com.luk3rr.mind.core.store.WorkspaceStore, id: Int): MaterialView =
        viewOf(checkNotNull(store.material(id)))

    @Suppress("TooGenericExceptionCaught")
    private suspend fun work(
        workspaceId: Int,
        materialId: Int,
        jobId: Int,
        kind: String,
        bytes: ByteArray,
        filename: String,
    ) {
        stores.writing(workspaceId) { store ->
            val at = Iso.format(nowMs())
            store.write {
                setJobState(jobId, "running", at)
                setMaterialStatus(materialId, "importing", null, null)
            }
            Result.Ok(Unit)
        }
        var progress = 0.0
        var message = ""
        val note: (Double, String) -> Unit = { value, text ->
            progress = value
            message = text
        }
        try {
            val extraction = if (kind == "text") {
                extractText(bytes, extensionOf(filename) in setOf(".md", ".markdown"), note)
            } else {
                checkNotNull(extractor).extract(kind, bytes, note)
            }
            val chunks = chunkSegments(extraction.segments).mapIndexed { index, draft ->
                StoredChunk(index, draft.page, draft.section, draft.text)
            }
            finish(workspaceId, materialId, jobId, extraction, chunks)
            onIndexed(workspaceId, materialId)
        } catch (failure: ExtractionException) {
            fail(workspaceId, materialId, jobId, progress, message, failure.code.name, failure.message.orEmpty())
        } catch (failure: Exception) {
            fail(
                workspaceId,
                materialId,
                jobId,
                progress,
                message,
                ErrorCode.EXTRACTION_FAILED.name,
                "Falha inesperada ao ler o arquivo.",
                failure.message ?: failure::class.simpleName.orEmpty(),
            )
        }
    }

    private suspend fun finish(
        workspaceId: Int,
        materialId: Int,
        jobId: Int,
        extraction: Extraction,
        chunks: List<StoredChunk>,
    ) {
        stores.writing(workspaceId) { store ->
            if (store.material(materialId) != null) {
                store.write {
                    finishMaterial(
                        materialId,
                        chunks,
                        extraction.pageCount,
                        extraction.ocrConfidence,
                        extraction.warnings.joinToString(" ").ifEmpty { null },
                    )
                    setJobState(jobId, "done", Iso.format(nowMs()))
                }
            }
            Result.Ok(Unit)
        }
    }

    @Suppress("LongParameterList") // what the failed job and the failed material both record
    private suspend fun fail(
        workspaceId: Int,
        materialId: Int,
        jobId: Int,
        progress: Double,
        message: String,
        code: String,
        detail: String,
        materialDetail: String = detail,
    ) {
        stores.writing(workspaceId) { store ->
            if (store.material(materialId) != null) {
                store.write {
                    setJobProgress(jobId, progress, message)
                    setMaterialStatus(materialId, "failed", code, materialDetail)
                    setJobState(jobId, "failed", Iso.format(nowMs()), code, detail)
                }
            }
            Result.Ok(Unit)
        }
    }
}
