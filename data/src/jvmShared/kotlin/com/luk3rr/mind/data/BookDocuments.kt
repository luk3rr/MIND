/*
 * Filename: BookDocuments.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.acervo.BookFormats
import com.luk3rr.mind.core.acervo.formatOf
import com.luk3rr.mind.core.reader.PdfDocuments
import com.luk3rr.mind.core.reader.PixelArea
import com.luk3rr.mind.core.reader.ReflowDocuments
import com.luk3rr.mind.core.reader.ReflowSpec
import com.luk3rr.mind.core.reader.TextPosition

/** Every document of the app behind one port: the flowing formats go to [flowing], all else is a PDF. */
@Suppress("TooManyFunctions") // one function for each thing the port asks of a document
internal class BookDocuments(private val pdf: PdfDocuments, private val flowing: ReflowDocuments) :
    ReflowDocuments,
    AutoCloseable {
    private fun engineOf(path: String) = if (formatOf(path) in BookFormats.FLOWING) flowing else pdf

    override suspend fun pageSizes(path: String) = engineOf(path).pageSizes(path)

    override suspend fun outline(path: String) = engineOf(path).outline(path)

    override suspend fun glyphs(path: String, page: Int) = engineOf(path).glyphs(path, page)

    override suspend fun layoutGlyphs(path: String, page: Int, recognize: Boolean) =
        engineOf(path).layoutGlyphs(path, page, recognize)

    override suspend fun draw(path: String, page: Int, scale: Double, area: PixelArea?) =
        engineOf(path).draw(path, page, scale, area)

    override suspend fun title(path: String) = engineOf(path).title(path)

    override suspend fun author(path: String) = engineOf(path).author(path)

    override suspend fun release(path: String) = engineOf(path).release(path)

    override suspend fun layout(path: String, spec: ReflowSpec) = flowing.layout(path, spec)

    override suspend fun positionOf(path: String, page: Int): TextPosition = flowing.positionOf(path, page)

    override suspend fun pageOf(path: String, position: TextPosition): Int = flowing.pageOf(path, position)

    override fun close() {
        (pdf as? AutoCloseable)?.close()
        (flowing as? AutoCloseable)?.close()
    }
}

/** [pdf] and the engine of the flowing books, whose notes of what it opens are kept in [dataDir]. */
internal fun withFlowingBooks(pdf: PdfDocuments, dataDir: String): PdfDocuments =
    BookDocuments(pdf, MuPdfDocuments(OpeningNotes(java.io.File(dataDir, "cache/opening"))))
