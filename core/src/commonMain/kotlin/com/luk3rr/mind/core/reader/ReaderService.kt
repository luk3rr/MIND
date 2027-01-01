/*
 * Filename: ReaderService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reader

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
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
import com.luk3rr.mind.core.library.readKey
import com.luk3rr.mind.core.library.readValue
import com.luk3rr.mind.core.reading.pagesRead
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.CancellationException
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

private const val REGION_DPI = 200.0
private const val POINTS_PER_INCH = 72.0

/** The `meta` key of the last page read of a material, by the identifier it has on every device. */
private fun positionKey(materialUid: String) = "reader.lastPage.$materialUid"

private suspend fun WorkspaceStore.positionKeyOf(materialId: Int): String? = materialUid(materialId)?.let(::positionKey)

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

/** Opens the original PDF of a material: sizes, page images, text, search, the reading position and crops. */
internal class ReaderService(
    private val stores: OpenWorkspaces,
    private val resolve: suspend (workspaceId: Int, storedPath: String) -> String?,
    private val documents: PdfDocuments?,
    private val pictures: ImageService,
    private val normalizer: TextNormalizer,
    private val clock: Clock,
    private val tz: TzOffset,
) {
    val available: Boolean get() = documents != null
    private val reading = documents?.let { PdfReading(it, normalizer) }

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
        block: suspend (PdfDocuments, OpenPdf) -> Result<T>,
    ): Result<T> {
        val engine = documents ?: return fail(ErrorCode.UNSUPPORTED_FILE, "Não é possível ler PDFs neste aparelho.")
        val found = file(workspaceId, materialId)
        if (found !is Result.Ok) return found as Result.Fail
        val (path, title) = found.data
        return checkNotNull(reading).with(path, title, "", page) { pdf -> block(engine, pdf) }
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
        withPdf(input.workspaceId, input.materialId) { _, pdf -> checkNotNull(reading).outline(pdf) }

    suspend fun page(input: ReaderRenderInput): Result<PageImage> =
        withPdf(input.workspaceId, input.materialId, input.page) { _, pdf ->
            checkNotNull(reading).page(pdf, input.page, input.scale)
        }

    suspend fun text(input: ReaderPageInput): Result<PageTextView> =
        withPdf(input.workspaceId, input.materialId, input.page) { engine, pdf ->
            val size = pdf.pages[input.page - 1]
            Result.Ok(PageTextView(size.width, size.height, textLines(engine.glyphs(pdf.path, input.page))))
        }

    /** The lines of a page with the place of every character, read from the picture when the page has no text. */
    suspend fun layout(input: ReaderPageInput): Result<PageLayout> =
        withPdf(input.workspaceId, input.materialId, input.page) { _, pdf ->
            checkNotNull(reading).layout(pdf, input.page, stores[input.workspaceId]?.writable == true)
        }

    suspend fun search(input: ReaderSearchInput): Result<ReaderSearch> =
        withPdf(input.workspaceId, input.materialId) { _, pdf -> checkNotNull(reading).search(pdf, input.query) }

    suspend fun locate(input: ReaderLocateInput): Result<ReaderLocation> =
        withPdf(input.workspaceId, input.materialId, input.page) { _, pdf ->
            checkNotNull(reading).locate(pdf, input.page, input.quote)
        }

    /**
     * Remembers the page the person was reading, so the next visit resumes there; the pages passed on the way count
     * for the day, and reaching the end marks it read.
     */
    suspend fun savePosition(input: ReaderPageInput): Result<EmptyOutput> {
        val found = file(input.workspaceId, input.materialId)
        if (found !is Result.Ok) return found as Result.Fail
        return stores.writing(input.workspaceId) { store ->
            val uid = checkNotNull(store.materialUid(input.materialId))
            val key = positionKey(uid)
            val before = store.meta()[key]?.toIntOrNull()
            val reached = reachedEnd(before, input.page, store.material(input.materialId)?.pageCount)
            // A mark already there is not written again, so that its date stays the one it was read.
            val mark = reached && store.meta()[readKey(uid)] != readValue(true)
            val read = pagesRead(before, input.page, store.material(input.materialId)?.pageCount)
            val day = StudyDay.of(clock(), tz)
            store.write {
                saveMeta(key, input.page.toString())
                if (mark) saveMeta(readKey(uid), readValue(true))
                if (read != null) addPages(input.materialId, day, read)
            }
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
