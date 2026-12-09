/*
 * Filename: PdfiumDocuments.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.os.ParcelFileDescriptor
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.reader.Glyph
import com.luk3rr.mind.core.reader.PdfDocuments
import com.luk3rr.mind.core.reader.PixelArea
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfPage
import io.legere.pdfiumandroid.PdfiumCore
import io.legere.pdfiumandroid.api.Bookmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

private const val OPEN_DOCUMENTS = 3

/** The binding gives sizes and positions in whole units, so they are asked in hundredths of a point. */
private const val FINE = 100
private const val POINTS_PER_INCH = 72

/** A page of this many pixels more than its size says is only rounding. */
private const val ROUNDING = 0.001
private const val PNG_QUALITY = 100

private val LIGATURES = 'ﬀ'..'ﬆ'

/** What PDFium writes for a hyphen that only broke a word at the end of a line. */
private val BREAKING_HYPHENS = charArrayOf('\u0002', '￾')

/** A file as it is on disk: a file that is changed is another document, so it is opened again. */
private data class FileVersion(val path: String, val length: Long, val modified: Long) {
    constructor(file: File) : this(file.path, file.length(), file.lastModified())
}

private class OpenDocument(val document: PdfDocument) {
    /** The sizes in points, asked of the file once: they are wanted on every call of the reader. */
    val sizes: List<PageSize> by lazy {
        document.getPageSizes(POINTS_PER_INCH * FINE).map {
            PageSize(it.width.toDouble() / FINE, it.height.toDouble() / FINE)
        }
    }
}

private fun cannotOpen(cause: Throwable): ExtractionException =
    if (cause.message.orEmpty().contains("password", true)) {
        ExtractionException(ErrorCode.PDF_PROTECTED, "O PDF está protegido por senha.", cause)
    } else {
        ExtractionException(ErrorCode.EXTRACTION_FAILED, "O PDF está corrompido ou não pôde ser aberto.", cause)
    }

/** The pixels a length of the page takes at a scale. */
private fun pixels(points: Double, scale: Double) = max(ceil(points * scale - ROUNDING).toInt(), 1)

/** The box of a character, from the coordinates of the PDF to points of the page as it is seen, from its top. */
private fun PdfPage.seen(box: RectF, size: PageSize): PageBox? {
    if (box.width() == 0f && box.height() == 0f) return null
    val device = mapRectToDevice(0, 0, (size.width * FINE).toInt(), (size.height * FINE).toInt(), 0, box)
    val left = min(device.left, device.right).toDouble() / FINE
    val top = min(device.top, device.bottom).toDouble() / FINE
    return PageBox(left, top, abs(device.width()).toDouble() / FINE, abs(device.height()).toDouble() / FINE)
}

/** Collects the characters of a page as the port wants them: the end of a line is a space without a box. */
private class GlyphLines {
    val glyphs = mutableListOf<Glyph>()
    private var line = 1

    fun add(ch: Char, box: () -> PageBox?) {
        when {
            ch == '\r' || ch == '\n' -> endLine()

            ch.isWhitespace() -> glyphs += Glyph(" ", null, line)

            ch in BREAKING_HYPHENS -> glyphs += Glyph("-", box(), line)

            else -> {
                val letters = if (ch in LIGATURES) nfkc(ch.toString()) else ch.toString()
                val at = box()
                letters.forEach { glyphs += Glyph(it.toString(), at, line) }
            }
        }
    }

    fun endLine() {
        if (glyphs.lastOrNull()?.line == line) {
            if (glyphs.last().ch != " ") glyphs += Glyph(" ", null, line)
            line += 1
        }
    }
}

private fun flatten(entries: List<Bookmark>, level: Int, into: MutableList<OutlineEntry>) {
    entries.forEach { entry ->
        val title = entry.title?.trim().orEmpty()
        if (title.isNotEmpty() && entry.pageIdx >= 0) {
            into += OutlineEntry(title, entry.pageIdx.toInt() + 1, level)
        }
        flatten(entry.children, level + 1, into)
    }
}

/**
 * Reads and draws PDF files with PDFium, keeping a few documents open; one call runs at a time. Each file is opened by
 * its descriptor, so only the parts asked for are read and a book of hundreds of megabytes costs little memory.
 */
@Suppress("TooManyFunctions") // one function for each thing the port asks of a document
internal class PdfiumDocuments :
    PdfDocuments,
    AutoCloseable {
    private val core by lazy { PdfiumCore() }
    private val open = linkedMapOf<FileVersion, OpenDocument>()
    private val guard = Mutex()

    /** How many documents are kept open. */
    internal val openCount: Int get() = open.size

    private fun load(path: String): OpenDocument {
        var descriptor: ParcelFileDescriptor? = null
        return try {
            descriptor = ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)
            OpenDocument(core.newDocument(descriptor))
        } catch (failure: IOException) {
            descriptor?.close()
            throw cannotOpen(failure)
        }
    }

    private fun closeOf(path: String, except: FileVersion? = null) {
        open.keys.filter { it.path == path && it != except }.forEach { open.remove(it)?.document?.close() }
    }

    private suspend fun <T> with(path: String, block: (OpenDocument) -> T): T = withContext(Dispatchers.IO) {
        guard.withLock {
            val version = FileVersion(File(path))
            closeOf(path, except = version)
            val opened = open.remove(version) ?: load(path)
            open[version] = opened
            while (open.size > OPEN_DOCUMENTS) open.remove(open.keys.first())?.document?.close()
            block(opened)
        }
    }

    private suspend fun <T> withPage(path: String, page: Int, block: (PdfPage, PageSize) -> T): T = with(path) {
        val opened = it.document.openPage(page - 1) ?: throw cannotOpen(IOException("page $page"))
        opened.use { _ -> block(opened, it.sizes[page - 1]) }
    }

    override suspend fun pageSizes(path: String) = with(path) { it.sizes }

    override suspend fun outline(path: String) = with(path) { opened ->
        buildList { flatten(opened.document.getTableOfContents(), 0, this) }
    }

    override suspend fun glyphs(path: String, page: Int): List<Glyph> = withPage(path, page) { opened, size ->
        opened.openTextPage().use { text ->
            val lines = GlyphLines()
            for (index in 0 until text.textPageCountChars()) {
                lines.add(text.textPageGetUnicode(index)) {
                    text.textPageGetCharBox(index)?.let { opened.seen(it, size) }
                }
            }
            lines.endLine()
            lines.glyphs.toList()
        }
    }

    override suspend fun draw(path: String, page: Int, scale: Double, area: PixelArea?): PageImage {
        val bitmap = withPage(path, page) { opened, size ->
            val width = pixels(size.width, scale)
            val height = pixels(size.height, scale)
            val part = area ?: PixelArea(0, 0, width, height)
            Bitmap.createBitmap(part.width, part.height, Bitmap.Config.ARGB_8888).also {
                it.eraseColor(Color.WHITE)
                opened.renderPageBitmap(it, -part.left, -part.top, width, height, renderAnnot = true)
            }
        }
        // Compressed outside the lock, so the text of a page can be read while another page is encoded.
        return withContext(Dispatchers.Default) {
            val png = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
            PageImage(png.toByteArray(), bitmap.width, bitmap.height).also { bitmap.recycle() }
        }
    }

    override suspend fun title(path: String): String? = with(path) { it.document.getDocumentMeta().title }

    override suspend fun author(path: String): String? = with(path) { it.document.getDocumentMeta().author }

    override suspend fun release(path: String) = withContext(Dispatchers.IO) {
        guard.withLock { closeOf(path) }
    }

    override fun close() {
        open.values.forEach { it.document.close() }
        open.clear()
    }
}
