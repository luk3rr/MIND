/*
 * Filename: reader/PdfReading.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reader

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.contract.ReaderHit
import com.luk3rr.mind.core.contract.ReaderLocation
import com.luk3rr.mind.core.contract.ReaderOutline
import com.luk3rr.mind.core.contract.ReaderSearch
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The largest page image drawn, in pixels (a larger zoom is lowered to fit). */
internal const val MAX_PIXELS = 16_000_000.0

/** The smallest scale a page is drawn at: below it the picture has no detail left. */
private const val MIN_SCALE = 0.1

/** The search stops collecting after this many occurrences. */
internal const val MAX_FOUND = 500

private const val CACHED_PAGES = 12
private const val CACHED_MINIATURES = 48

/** Pictures smaller than this are miniatures, kept apart so a list of them does not push the pages out. */
private const val SMALL_PIXELS = 300_000
private const val HUNDREDTHS = 100

/**
 * The scale to draw an area of [points] square points when [asked]: the one place that limits how a PDF is drawn.
 * It is raised to [MIN_SCALE] and then lowered when the picture would pass [MAX_PIXELS].
 */
fun safeScale(asked: Double, points: Double) = min(max(asked, MIN_SCALE), sqrt(MAX_PIXELS / max(points, 1.0)))

/**
 * A readable PDF: where it is, its title and the size of its pages. [version] says which state of the file this is, so
 * what was drawn from an earlier state of a file that was edited is not shown again.
 */
internal class OpenPdf(val path: String, val title: String, val pages: List<PageSize>, val version: String = "")

/** The last drawn pages, so going back and forth does not draw the same page again. */
private class PageCache(private val size: Int) {
    private val entries = linkedMapOf<String, PageImage>()
    private val guard = Mutex()

    suspend fun get(key: String, draw: suspend () -> PageImage): PageImage {
        guard.withLock { entries.remove(key)?.also { entries[key] = it } }?.let { return it }
        val drawn = draw()
        guard.withLock {
            entries[key] = drawn
            while (entries.size > size) entries.remove(entries.keys.first())
        }
        return drawn
    }
}

/** What the reader does with a PDF whatever the place it came from: a material of a workspace or a book. */
internal class PdfReading(private val documents: PdfDocuments, private val normalizer: TextNormalizer) {
    private val cache = PageCache(CACHED_PAGES)
    private val miniatures = PageCache(CACHED_MINIATURES)

    /** Runs [block] over the PDF at [path]; [page], when given, must exist in it. */
    suspend fun <T> with(
        path: String,
        title: String,
        version: String,
        page: Int? = null,
        block: suspend (OpenPdf) -> Result<T>,
    ): Result<T> = try {
        val pages = documents.pageSizes(path)
        if (page != null && page > pages.size) {
            fail(ErrorCode.VALIDATION_ERROR, "A página não existe no PDF.")
        } else {
            block(OpenPdf(path, title, pages, version))
        }
    } catch (refused: ExtractionException) {
        fail(refused.code, refused.message.orEmpty())
    }

    suspend fun outline(pdf: OpenPdf): Result<ReaderOutline> {
        val entries = documents.outline(pdf.path).filter { it.page in 1..pdf.pages.size && it.title.isNotBlank() }
        return Result.Ok(ReaderOutline(entries))
    }

    suspend fun page(pdf: OpenPdf, number: Int, asked: Double): Result<PageImage> {
        val size = pdf.pages[number - 1]
        val key = "${pdf.path}|${pdf.version}:$number:${(asked * HUNDREDTHS).roundToInt()}"
        val scale = safeScale(asked, size.width * size.height)
        val held = if (size.width * size.height * scale * scale < SMALL_PIXELS) miniatures else cache
        return Result.Ok(held.get(key) { documents.draw(pdf.path, number, scale) })
    }

    /** The lines of a page with the place of every character, read from the picture when the page has no text. */
    suspend fun layout(pdf: OpenPdf, number: Int, recognize: Boolean): Result<PageLayout> {
        val size = pdf.pages[number - 1]
        val read = documents.layoutGlyphs(pdf.path, number, recognize)
        return Result.Ok(PageLayout(size.width, size.height, pageLayout(read.glyphs), read.recognized))
    }

    suspend fun search(pdf: OpenPdf, query: String): Result<ReaderSearch> {
        val hits = mutableListOf<ReaderHit>()
        var page = 1
        while (page <= pdf.pages.size && hits.size <= MAX_FOUND) {
            findOccurrences(documents.glyphs(pdf.path, page), query, normalizer).forEach { hits += ReaderHit(page, it) }
            page += 1
        }
        return Result.Ok(ReaderSearch(hits.take(MAX_FOUND), hits.size > MAX_FOUND))
    }

    suspend fun locate(pdf: OpenPdf, number: Int, quote: String): Result<ReaderLocation> =
        Result.Ok(ReaderLocation(locateQuote(documents.glyphs(pdf.path, number), quote, normalizer)))
}
