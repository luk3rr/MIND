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
import com.luk3rr.mind.core.jobs.JobFailure
import com.luk3rr.mind.core.jobs.JobRunner
import com.luk3rr.mind.core.library.viewOf
import com.luk3rr.mind.core.store.StoredChunk
import com.luk3rr.mind.core.store.WorkspaceWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    private val jobs: JobRunner,
    private val nowMs: Clock,
    private val ids: IdSource,
    private val writeFile: suspend (workspaceId: Int, storedPath: String, bytes: ByteArray) -> Unit,
    private val extractor: MaterialExtractor? = null,
    private val onIndexed: suspend (workspaceId: Int, materialId: Int) -> Unit = { _, _ -> },
    private val maxUploadMb: Long = DEFAULT_MAX_UPLOAD_MB,
) {
    /** The extensions of the files that can be read here. */
    val extensions: List<String> =
        KINDS.filterValues { it == "text" || extractor?.supports(it) == true }.keys.map { it.removePrefix(".") }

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
        jobs.launch(workspaceId, jobId) { read(workspaceId, materialId, jobId, kind, file.bytes, filename) }
        return view
    }

    private suspend fun store(store: com.luk3rr.mind.core.store.WorkspaceStore, id: Int): MaterialView =
        viewOf(checkNotNull(store.material(id)))

    @Suppress("LongParameterList") // what the job that reads one file works on
    private suspend fun read(
        workspaceId: Int,
        materialId: Int,
        jobId: Int,
        kind: String,
        bytes: ByteArray,
        filename: String,
    ) {
        jobs.write(workspaceId) { setMaterialStatus(materialId, "importing", null, null) }
        var progress: Pair<Double, String>? = null
        val note: (Double, String) -> Unit = { value, text -> progress = value to text }
        try {
            // Away from the thread the jobs take turns on: a large file takes a while to read.
            val extraction = withContext(Dispatchers.Default) {
                if (kind == "text") {
                    extractText(bytes, extensionOf(filename) in setOf(".md", ".markdown"), note)
                } else {
                    checkNotNull(extractor).extract(kind, bytes, note)
                }
            }
            store(workspaceId, materialId, extraction)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
            // The material keeps what happened; the job only says so when the reader explained it.
            val known = failure as? ExtractionException
            val code = known?.code ?: ErrorCode.EXTRACTION_FAILED
            val detail = failure.message ?: failure::class.simpleName.orEmpty()
            failMaterial(workspaceId, materialId, jobId, progress, code, detail)
            throw JobFailure(code, if (known != null) detail else "Falha inesperada ao ler o arquivo.", failure)
        }
        onIndexed(workspaceId, materialId)
    }

    private suspend fun store(workspaceId: Int, materialId: Int, extraction: Extraction) {
        val chunks = chunkSegments(extraction.segments).mapIndexed { index, draft ->
            StoredChunk(index, draft.page, draft.section, draft.text)
        }
        val notes = extraction.warnings.joinToString(" ").ifEmpty { null }
        whileItExists(workspaceId, materialId) {
            finishMaterial(materialId, chunks, extraction.pageCount, extraction.ocrConfidence, notes)
        }
    }

    /** Writes about a material, unless it was deleted while it was being read. */
    private suspend fun whileItExists(workspaceId: Int, materialId: Int, block: WorkspaceWriter.() -> Unit) {
        stores.writing(workspaceId) { store ->
            if (store.material(materialId) != null) store.write(block)
            Result.Ok(Unit)
        }
    }

    @Suppress("LongParameterList") // what the failed material and its job record
    private suspend fun failMaterial(
        workspaceId: Int,
        materialId: Int,
        jobId: Int,
        progress: Pair<Double, String>?,
        code: ErrorCode,
        detail: String,
    ) {
        whileItExists(workspaceId, materialId) {
            progress?.let { (value, text) -> setJobProgress(jobId, value, text) }
            setMaterialStatus(materialId, "failed", code.name, detail)
        }
    }
}
