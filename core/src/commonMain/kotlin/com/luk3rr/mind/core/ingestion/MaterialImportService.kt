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
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.MaterialFileError
import com.luk3rr.mind.core.contract.MaterialImportOutput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.jobs.JobRunner

internal const val MAX_FILENAME = 120
private const val WEB_KIND = "url"
private const val DOWNLOADING = 0.1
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
class MaterialFile(
    val name: String,
    val bytes: ByteArray,
    /** The title of the material; its file name without the extension when `null`. */
    val title: String? = null,
)

/** Reads the text of the kinds of file the platform can read beyond plain text (PDF, Word). */
interface MaterialExtractor {
    fun supports(kind: String): Boolean

    suspend fun extract(kind: String, bytes: ByteArray, progress: (Double, String) -> Unit): Extraction
}

/** A material about to be added. */
private class NewMaterial(
    val title: String,
    val kind: String,
    val filename: String,
    val storedPath: String,
    val sourceUrl: String?,
)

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
    private val web: WebPages? = null,
    onIndexed: suspend (workspaceId: Int, materialId: Int) -> Unit = { _, _ -> },
    private val maxUploadMb: Long = DEFAULT_MAX_UPLOAD_MB,
) {
    private val indexing = Indexing(stores, jobs, onIndexed)

    /** Whether web pages can be added here. */
    val readsWebPages: Boolean = web != null && extractor?.supports(WEB_KIND) == true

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

    private fun refuse(message: String) = fail(ErrorCode.UNSUPPORTED_FILE, message)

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
        val dot = filename.lastIndexOf('.')
        val title = file.title ?: if (suffix.isEmpty()) filename else filename.substring(0, dot)
        val created = create(workspaceId, NewMaterial(title, kind, filename, storedPath, null))
        val (materialId, jobId) = (created as? Result.Ok)?.data ?: return created as Result.Fail
        val view = shown(workspaceId, materialId)
        indexing.start(workspaceId, materialId, jobId) { note ->
            if (kind == "text") {
                extractText(file.bytes, extensionOf(filename) in setOf(".md", ".markdown"), note)
            } else {
                checkNotNull(extractor).extract(kind, file.bytes, note)
            }
        }
        return view
    }

    /** Queues the download and indexing of a web page. */
    suspend fun importUrl(workspaceId: Int, rawUrl: String): Result<MaterialView> {
        val pages = web?.takeIf { readsWebPages }
            ?: return refuse("Ainda não é possível importar páginas da web neste app.")
        return try {
            queuePage(workspaceId, pages, rawUrl)
        } catch (refused: ExtractionException) {
            val message = refused.message.orEmpty()
            fail(refused.code, message, listOf(FieldError("url", message)))
        }
    }

    private suspend fun queuePage(workspaceId: Int, pages: WebPages, rawUrl: String): Result<MaterialView> {
        val (url, address) = validateUrl(pages, rawUrl)
        val label = pageLabel(address)
        val storedPath = "files/${ids.newId().replace("-", "")}/$PAGE_NAME"
        val created = create(workspaceId, NewMaterial(label.title, WEB_KIND, label.filename, storedPath, url))
        val (materialId, jobId) = (created as? Result.Ok)?.data ?: return created as Result.Fail
        val view = shown(workspaceId, materialId)
        indexing.start(workspaceId, materialId, jobId) { note ->
            note(DOWNLOADING, "baixando a página")
            val page = fetchPage(pages, url)
            writeFile(workspaceId, storedPath, page.body)
            checkNotNull(extractor).extract(WEB_KIND, page.body, note)
        }
        return view
    }

    /** Adds the material and the job that will read it; answers their ids. */
    private suspend fun create(workspaceId: Int, new: NewMaterial): Result<Pair<Int, Int>> =
        stores.writing(workspaceId) { store ->
            val at = Iso.format(nowMs())
            var created = 0 to 0
            store.write {
                val material = insertMaterial(new.title, new.kind, new.filename, new.storedPath, new.sourceUrl, at)
                val job = insertJob("import", at)
                setMaterialJob(material, job)
                created = material to job
            }
            Result.Ok(created)
        }

    private suspend fun shown(workspaceId: Int, materialId: Int): Result<MaterialView> = stores.reading(workspaceId) {
        Result.Ok(com.luk3rr.mind.core.library.viewOf(checkNotNull(it.material(materialId))))
    }
}
