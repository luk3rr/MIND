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

/** The reader of the books of the catalog: the same reading as the materials', over a book chosen by its identity. */
internal class BookReader(
    private val service: AcervoService,
    private val documents: PdfDocuments,
    private val reading: PdfReading,
) {
    private suspend fun <T> onBook(
        root: String,
        uid: String,
        page: Int? = null,
        block: suspend (OpenPdf) -> Result<T>,
    ): Result<T> = when (val located = service.locate(root, uid)) {
        is Result.Fail -> located
        is Result.Ok -> reading.with(located.data.path, located.data.title, located.data.version, page, block)
    }

    suspend fun info(root: String, uid: String): Result<BookReaderInfo> = when (val opened = service.open(root, uid)) {
        is Result.Fail -> opened

        is Result.Ok -> onBook(root, uid) { pdf ->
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
        return Result.Ok(EmptyOutput())
    }
}
