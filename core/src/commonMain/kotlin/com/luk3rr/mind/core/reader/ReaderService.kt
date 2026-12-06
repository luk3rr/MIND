/*
 * Filename: ReaderService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reader

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.contract.CroppedImage
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ImagePutInput
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.contract.PageTextView
import com.luk3rr.mind.core.contract.ReaderCropInput
import com.luk3rr.mind.core.contract.ReaderHit
import com.luk3rr.mind.core.contract.ReaderInfo
import com.luk3rr.mind.core.contract.ReaderLocateInput
import com.luk3rr.mind.core.contract.ReaderLocation
import com.luk3rr.mind.core.contract.ReaderOutline
import com.luk3rr.mind.core.contract.ReaderPageInput
import com.luk3rr.mind.core.contract.ReaderRenderInput
import com.luk3rr.mind.core.contract.ReaderSearch
import com.luk3rr.mind.core.contract.ReaderSearchInput
import com.luk3rr.mind.core.contract.ReaderTargetInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.images.ImageService
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The largest page image drawn, in pixels (a larger zoom is lowered to fit). */
internal const val MAX_PIXELS = 16_000_000.0

/** The search stops collecting after this many occurrences. */
internal const val MAX_FOUND = 500

private const val REGION_DPI = 200.0
private const val POINTS_PER_INCH = 72.0
private const val CACHED_PAGES = 12
private const val HUNDREDTHS = 100

/** The `meta` key of the last page read of a material, by the identifier it has on every device. */
private fun positionKey(materialUid: String) = "reader.lastPage.$materialUid"

private suspend fun WorkspaceStore.positionKeyOf(materialId: Int): String? = materialUid(materialId)?.let(::positionKey)

/** The scale to draw an area of [points] square points, lowered when the picture would pass [MAX_PIXELS]. */
private fun safeScale(asked: Double, points: Double) = min(asked, sqrt(MAX_PIXELS / max(points, 1.0)))

/** The pixels of a rectangle given in fractions of a page, and the scale to draw them at. */
internal fun regionArea(size: PageSize, rect: PageBox): Pair<Double, PixelArea> {
    val x0 = rect.x.coerceIn(0.0, 1.0)
    val y0 = rect.y.coerceIn(0.0, 1.0)
    val x1 = (rect.x + rect.width).coerceIn(0.0, 1.0)
    val y1 = (rect.y + rect.height).coerceIn(0.0, 1.0)
    val scale = safeScale(REGION_DPI / POINTS_PER_INCH, (x1 - x0) * size.width * (y1 - y0) * size.height)
    val left = floor(x0 * size.width * scale).toInt()
    val top = floor(y0 * size.height * scale).toInt()
    val width = max(ceil(x1 * size.width * scale).toInt() - left, 1)
    val height = max(ceil(y1 * size.height * scale).toInt() - top, 1)
    return scale to PixelArea(left, top, width, height)
}

/** What the person sees when drawing an area fails: the reader goes on, only the cut is lost. */
private fun cropFailed(failure: Throwable): Result<CroppedImage> {
    val reason = if (failure is OutOfMemoryError) "falta de memória" else failure::class.simpleName.orEmpty()
    return fail(ErrorCode.INTERNAL_ERROR, "Não foi possível recortar esta área do PDF ($reason).")
}

/** The last drawn pages, so going back and forth does not draw the same page again. */
private class PageCache {
    private val entries = linkedMapOf<String, PageImage>()
    private val guard = Mutex()

    suspend fun get(key: String, draw: suspend () -> PageImage): PageImage {
        guard.withLock { entries.remove(key)?.also { entries[key] = it } }?.let { return it }
        val drawn = draw()
        guard.withLock {
            entries[key] = drawn
            while (entries.size > CACHED_PAGES) entries.remove(entries.keys.first())
        }
        return drawn
    }
}

/** A readable PDF of a material. */
private class Pdf(val path: String, val title: String, val pages: List<PageSize>)

/** Opens the original PDF of a material: sizes, page images, text, search, the reading position and crops. */
internal class ReaderService(
    private val stores: OpenWorkspaces,
    private val resolve: suspend (workspaceId: Int, storedPath: String) -> String?,
    private val documents: PdfDocuments?,
    private val pictures: ImageService,
    private val normalizer: TextNormalizer,
) {
    val available: Boolean get() = documents != null
    private val cache = PageCache()

    private suspend fun file(workspaceId: Int, materialId: Int): Result<Pair<String, String>> =
        stores.reading(workspaceId) { store ->
            val material = store.material(materialId)
                ?: return@reading fail(ErrorCode.MATERIAL_NOT_FOUND, "Material não encontrado.")
            val path = resolve(workspaceId, material.storedPath)
            when {
                path == null -> fail(ErrorCode.FILE_MISSING, "O arquivo original não foi encontrado.")
                material.kind != "pdf" -> fail(ErrorCode.UNSUPPORTED_FILE, "O leitor abre apenas arquivos PDF.")
                else -> Result.Ok(path to material.title)
            }
        }

    /** Runs [block] over the PDF of a material; [page], when given, must exist in it. */
    private suspend fun <T> withPdf(
        workspaceId: Int,
        materialId: Int,
        page: Int? = null,
        block: suspend (PdfDocuments, Pdf) -> Result<T>,
    ): Result<T> {
        val engine = documents ?: return fail(ErrorCode.UNSUPPORTED_FILE, "Não é possível ler PDFs neste aparelho.")
        val found = file(workspaceId, materialId)
        if (found !is Result.Ok) return found as Result.Fail
        val (path, title) = found.data
        return try {
            val pages = engine.pageSizes(path)
            if (page != null && page > pages.size) {
                fail(ErrorCode.VALIDATION_ERROR, "A página não existe no PDF.")
            } else {
                block(engine, Pdf(path, title, pages))
            }
        } catch (refused: ExtractionException) {
            fail(refused.code, refused.message.orEmpty())
        }
    }

    suspend fun info(input: ReaderTargetInput): Result<ReaderInfo> =
        withPdf(input.workspaceId, input.materialId) { _, pdf ->
            stores.reading(input.workspaceId) { store ->
                val saved = store.positionKeyOf(input.materialId)?.let { store.meta()[it] }?.toIntOrNull()
                val last = saved?.takeIf { it in 1..pdf.pages.size }
                Result.Ok(ReaderInfo(pdf.title, pdf.pages.size, pdf.pages, last))
            }
        }

    suspend fun outline(input: ReaderTargetInput): Result<ReaderOutline> =
        withPdf(input.workspaceId, input.materialId) { engine, pdf ->
            val entries = engine.outline(pdf.path).filter { it.page in 1..pdf.pages.size && it.title.isNotBlank() }
            Result.Ok(ReaderOutline(entries))
        }

    suspend fun page(input: ReaderRenderInput): Result<PageImage> =
        withPdf(input.workspaceId, input.materialId, input.page) { engine, pdf ->
            val size = pdf.pages[input.page - 1]
            val key = "${pdf.path}:${input.page}:${(input.scale * HUNDREDTHS).roundToInt()}"
            val scale = safeScale(input.scale, size.width * size.height)
            Result.Ok(cache.get(key) { engine.draw(pdf.path, input.page, scale) })
        }

    suspend fun text(input: ReaderPageInput): Result<PageTextView> =
        withPdf(input.workspaceId, input.materialId, input.page) { engine, pdf ->
            val size = pdf.pages[input.page - 1]
            Result.Ok(PageTextView(size.width, size.height, textLines(engine.glyphs(pdf.path, input.page))))
        }

    /** The lines of a page with the place of every character, read from the picture when the page has no text. */
    suspend fun layout(input: ReaderPageInput): Result<PageLayout> =
        withPdf(input.workspaceId, input.materialId, input.page) { engine, pdf ->
            val size = pdf.pages[input.page - 1]
            val read = engine.layoutGlyphs(pdf.path, input.page, stores[input.workspaceId]?.writable == true)
            Result.Ok(PageLayout(size.width, size.height, pageLayout(read.glyphs), read.recognized))
        }

    suspend fun search(input: ReaderSearchInput): Result<ReaderSearch> =
        withPdf(input.workspaceId, input.materialId) { engine, pdf ->
            val hits = mutableListOf<ReaderHit>()
            var page = 1
            while (page <= pdf.pages.size && hits.size <= MAX_FOUND) {
                findOccurrences(engine.glyphs(pdf.path, page), input.query, normalizer)
                    .forEach { hits += ReaderHit(page, it) }
                page += 1
            }
            Result.Ok(ReaderSearch(hits.take(MAX_FOUND), hits.size > MAX_FOUND))
        }

    suspend fun locate(input: ReaderLocateInput): Result<ReaderLocation> =
        withPdf(input.workspaceId, input.materialId, input.page) { engine, pdf ->
            Result.Ok(ReaderLocation(locateQuote(engine.glyphs(pdf.path, input.page), input.quote, normalizer)))
        }

    /** Remembers the page the person was reading, so the next visit resumes there. */
    suspend fun savePosition(input: ReaderPageInput): Result<EmptyOutput> {
        val found = file(input.workspaceId, input.materialId)
        if (found !is Result.Ok) return found as Result.Fail
        return stores.writing(input.workspaceId) { store ->
            val key = checkNotNull(store.positionKeyOf(input.materialId))
            store.write { saveMeta(key, input.page.toString()) }
            Result.Ok(EmptyOutput())
        }
    }

    suspend fun cropRegion(input: ReaderCropInput): Result<CroppedImage> =
        withPdf(input.workspaceId, input.materialId, input.page) { engine, pdf ->
            val (scale, area) = regionArea(pdf.pages[input.page - 1], input.rect)
            val cut = try {
                engine.draw(pdf.path, input.page, scale, area)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
                return@withPdf cropFailed(failure)
            } catch (failure: OutOfMemoryError) {
                return@withPdf cropFailed(failure)
            }
            stores.writing(input.workspaceId) { store ->
                when (val put = pictures.put(store, ImagePutInput(input.workspaceId, cut.png, confirmLarge = true))) {
                    is Result.Fail -> put

                    is Result.Ok -> {
                        val (ref, info) = put.data.ref to put.data.info
                        if (ref == null || info == null) {
                            fail(ErrorCode.INTERNAL_ERROR, "A imagem não pôde ser guardada.")
                        } else {
                            Result.Ok(CroppedImage(ref, info))
                        }
                    }
                }
            }
        }
}
