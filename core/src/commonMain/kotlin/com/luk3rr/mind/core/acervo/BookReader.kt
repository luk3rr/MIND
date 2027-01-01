/*
 * Filename: acervo/BookReader.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.core.contract.ReaderInfo
import com.luk3rr.mind.core.contract.ReaderLocation
import com.luk3rr.mind.core.contract.ReaderOutline
import com.luk3rr.mind.core.contract.ReaderSearch
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.reader.OpenPdf
import com.luk3rr.mind.core.reader.PdfDocuments
import com.luk3rr.mind.core.reader.PdfReading
import com.luk3rr.mind.core.reader.ReflowDocuments
import com.luk3rr.mind.core.reader.ReflowSpec
import com.luk3rr.mind.core.reader.TextPosition
import com.luk3rr.mind.core.store.BookPositionRow

/**
 * The reader of the books of the catalog: the same reading as the materials', over a book chosen by its identity. A
 * flowing book is also laid out for the screen, and its place is kept in its text.
 */
@Suppress("TooManyFunctions") // one function for each thing asked of the reader
internal class BookReader(
    private val service: AcervoService,
    private val documents: PdfDocuments,
    private val reading: PdfReading,
) {
    /**
     * The place a page of the current layout stands for. It is kept while the person stays on the page: taking it again
     * from the top of the page after each new layout would walk backwards.
     */
    private class Anchor(val page: Int, val place: TextPosition)

    private val anchors = mutableMapOf<String, Anchor>()
    private val layouts = mutableMapOf<String, ReflowSpec>()

    private val flowing get() = documents as? ReflowDocuments

    private suspend fun <T> onBook(
        root: String,
        uid: String,
        page: Int? = null,
        block: suspend (OpenPdf) -> Result<T>,
    ): Result<T> = when (val located = service.locate(root, uid)) {
        is Result.Fail -> located

        is Result.Ok -> {
            // What was drawn in one layout is not what another one shows.
            val version = "${located.data.version}|${layouts[uid].takeIf {
                located.data.format in BookFormats.FLOWING
            }}"
            reading.with(located.data.path, located.data.title, version, page, block)
        }
    }

    fun openWith(uid: String, format: String?) = service.openWith(uid, format)

    suspend fun info(root: String, uid: String): Result<BookReaderInfo> = when (val opened = service.open(root, uid)) {
        is Result.Fail -> opened

        is Result.Ok -> if (opened.data.format in BookFormats.FLOWING) {
            anchors.remove(uid)
            val empty = ReaderInfo(opened.data.title, 0, emptyList(), null)
            Result.Ok(BookReaderInfo(empty, null, opened.data.continuous, flowing = true))
        } else {
            onBook(root, uid) { pdf ->
                val last = opened.data.page.takeIf { it in 1..pdf.pages.size }
                Result.Ok(
                    BookReaderInfo(
                        ReaderInfo(pdf.title, pdf.pages.size, pdf.pages, last),
                        opened.data.zoom,
                        opened.data.continuous,
                    ),
                )
            }
        }
    }

    suspend fun arrange(root: String, uid: String, spec: ReflowSpec, from: Int?): Result<BookArrangement> {
        val engine = flowing ?: return service.unsupported()
        return when (val opened = service.open(root, uid)) {
            is Result.Fail -> opened

            is Result.Ok -> {
                val path = opened.data.path
                var place = opened.data.position ?: TextPosition(0, 0)
                onBook(root, uid) {
                    from?.let { place = placeOf(engine, uid, path, it) }
                    engine.layout(path, spec)
                    layouts[uid] = spec
                    val page = engine.pageOf(path, place)
                    anchors[uid] = Anchor(page, place)
                    val pages = engine.pageSizes(path)
                    val info = ReaderInfo(opened.data.title, pages.size, pages, page)
                    Result.Ok(BookArrangement(info, page))
                }
            }
        }
    }

    private suspend fun placeOf(engine: ReflowDocuments, uid: String, path: String, page: Int): TextPosition =
        anchors[uid]?.takeIf { it.page == page }?.place ?: engine.positionOf(path, page)

    suspend fun savePosition(
        root: String,
        uid: String,
        page: Int,
        zoom: Double?,
        continuous: Boolean?,
    ): Result<EmptyOutput> {
        val located = service.locate(root, uid)
        if (located !is Result.Ok) return located as Result.Fail
        val format = located.data.format
        val engine = flowing.takeIf { format in BookFormats.FLOWING }
            ?: return service.saveState(uid, page, zoom, continuous)
        // A book that was never laid out for a screen has no page the person saw.
        if (layouts[uid] == null) return Result.Ok(EmptyOutput())
        return onBook(root, uid, page) { pdf ->
            val place = placeOf(engine, uid, pdf.path, page)
            anchors[uid] = Anchor(page, place)
            val row = BookPositionRow(uid, format, place.chapter, place.offset, page.toDouble() / pdf.pages.size)
            service.savePlace(row, page, continuous)
        }
    }

    suspend fun outline(root: String, uid: String): Result<ReaderOutline> = onBook(root, uid) { reading.outline(it) }

    suspend fun page(root: String, uid: String, number: Int, scale: Double): Result<PageImage> =
        onBook(root, uid, number) { reading.page(it, number, scale) }

    suspend fun layout(root: String, uid: String, number: Int): Result<PageLayout> =
        onBook(root, uid, number) { reading.layout(it, number, service.canWrite()) }

    suspend fun search(root: String, uid: String, query: String): Result<ReaderSearch> =
        onBook(root, uid) { reading.search(it, query) }

    suspend fun locate(root: String, uid: String, number: Int, quote: String): Result<ReaderLocation> =
        onBook(root, uid, number) { reading.locate(it, number, quote) }

    /** Lets go of the file once the reader of the book is closed. */
    suspend fun release(root: String, uid: String): Result<EmptyOutput> {
        (service.locate(root, uid) as? Result.Ok)?.let { documents.release(it.data.path) }
        anchors.remove(uid)
        layouts.remove(uid)
        return Result.Ok(EmptyOutput())
    }
}
