/*
 * Filename: MuPdfDocuments.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.artifex.mupdf.fitz.ColorSpace
import com.artifex.mupdf.fitz.Document
import com.artifex.mupdf.fitz.DrawDevice
import com.artifex.mupdf.fitz.Matrix
import com.artifex.mupdf.fitz.Outline
import com.artifex.mupdf.fitz.Pixmap
import com.artifex.mupdf.fitz.Quad
import com.artifex.mupdf.fitz.Rect
import com.artifex.mupdf.fitz.StructuredText
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.reader.Glyph
import com.luk3rr.mind.core.reader.PageColors
import com.luk3rr.mind.core.reader.PixelArea
import com.luk3rr.mind.core.reader.ReflowDocuments
import com.luk3rr.mind.core.reader.ReflowSpec
import com.luk3rr.mind.core.reader.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.floor
import kotlin.math.max

private const val OPEN_BOOKS = 2
private const val ROUNDING = 0.001
private const val WHITE = 255
private const val RGB = 0xFFFFFF

/** A page narrower than this, in points, is that of a phone, where the margins of a desktop waste the screen. */
private const val NARROW_PAGE = 500.0

/** The page of a book nothing asked to lay out yet, as for its cover or its title. */
private val DEFAULT_SPEC = ReflowSpec(450.0, 600.0, 12.0, PageColors(0x000000, 0xFFFFFF))

private val HYPHENS = setOf('-'.code, 0xAD, 0x2010, 0x2011)

private fun hex(color: Int) = "#%06x".format(color and RGB)

/** Every color of the book gives way to those of the theme, so no text is left over a background it cannot be read. */
private fun styleOf(spec: ReflowSpec) =
    "* { color: ${hex(spec.colors.text)} !important; background-color: transparent !important; } " +
        "body { background-color: ${hex(spec.colors.background)} !important; }" +
        if (spec.width <
            NARROW_PAGE
        ) {
            " @page { margin: 1.5em 0.5em !important; } body { margin: 0 !important; }"
        } else {
            ""
        }

private fun counts(code: Int) = code !in HYPHENS && !Character.isWhitespace(code) && !Character.isSpaceChar(code)

private fun boxOf(quad: Quad): PageBox {
    val left = minOf(quad.ul_x, quad.ll_x)
    val top = minOf(quad.ul_y, quad.ur_y)
    val width = maxOf(quad.ur_x, quad.lr_x) - left
    val height = maxOf(quad.ll_y, quad.lr_y) - top
    return PageBox(left.toDouble(), top.toDouble(), width.toDouble(), height.toDouble())
}

/** The characters of a page, flat page numbers from 0. */
private fun glyphsOf(document: Document, index: Int): List<Glyph> {
    val page = document.loadPage(index)
    var text: StructuredText? = null
    try {
        text = page.toStructuredText()
        val lines = text.blocks.flatMap { it.lines.asList() }
        return lines.flatMapIndexed { at, line ->
            line.chars.map { Glyph(String(Character.toChars(it.c)), boxOf(it.quad), at + 1) } +
                Glyph(" ", null, at + 1)
        }
    } finally {
        text?.destroy()
        page.destroy()
    }
}

/** An open book in one layout, with how many characters each page that was counted has. */
private class Book(val version: Version, val spec: ReflowSpec, val document: Document) {
    val pages: Int = document.countPages()
    private val lengths = mutableMapOf<Int, Int>()

    fun lengthOf(index: Int): Int = lengths.getOrPut(index) {
        glyphsOf(document, index).sumOf { glyph -> if (counts(glyph.ch.codePointAt(0))) 1L else 0L }.toInt()
    }

    /** The flat number of the first page of a chapter. */
    fun startOf(chapter: Int): Int = (0 until chapter).sumOf { document.countPages(it) }

    data class Version(val path: String, val length: Long, val modified: Long) {
        constructor(file: File) : this(file.path, file.length(), file.lastModified())
    }
}

private fun laidOut(file: File, document: Document, spec: ReflowSpec): Book {
    if (document.needsPassword()) throw bookRefused()
    document.style(true, styleOf(spec))
    document.layout(spec.width.toFloat(), spec.height.toFloat(), spec.em.toFloat())
    val book = Book(Book.Version(file), spec, document)
    if (book.pages == 0) throw bookRefused()
    return book
}

@Suppress("TooGenericExceptionCaught") // the binding reports every failure of the engine as a RuntimeException
private fun open(file: File, spec: ReflowSpec): Book {
    checkBook(file)
    var document: Document? = null
    var book: Book? = null
    try {
        document = Document.openDocument(file.path)
        book = laidOut(file, document, spec)
        return book
    } catch (failure: RuntimeException) {
        throw bookRefused(failure)
    } finally {
        if (book == null) document?.destroy()
    }
}

/** Only whole pixels of the page: a last one half covered would keep the white under it, a line on a dark page. */
private fun pixels(points: Double, scale: Double) = max(floor(points * scale + ROUNDING).toInt(), 1)

private fun render(book: Book, page: Int, scale: Double, area: PixelArea?): PageImage {
    val part = area ?: PixelArea(0, 0, pixels(book.spec.width, scale), pixels(book.spec.height, scale))
    val bounds = Rect(
        part.left.toFloat(),
        part.top.toFloat(),
        (part.left + part.width).toFloat(),
        (part.top + part.height).toFloat(),
    )
    val loaded = book.document.loadPage(page - 1)
    val pixmap = Pixmap(ColorSpace.DeviceRGB, bounds, false)
    try {
        pixmap.clear(WHITE)
        val device = DrawDevice(pixmap)
        try {
            loaded.run(device, Matrix(scale.toFloat()))
            device.close()
        } finally {
            device.destroy()
        }
        val png = pixmap.asPNG()
        try {
            return PageImage(png.asByteArray(), part.width, part.height)
        } finally {
            png.destroy()
        }
    } finally {
        pixmap.destroy()
        loaded.destroy()
    }
}

private fun entriesOf(document: Document, outline: Array<Outline>?, level: Int): List<OutlineEntry> =
    outline.orEmpty().flatMap { item ->
        val page = item.uri?.let { document.pageNumberFromLocation(document.resolveLink(it)) } ?: -1
        val entry = item.title?.takeIf { page >= 0 }?.let { OutlineEntry(it, page + 1, level) }
        listOfNotNull(entry) + entriesOf(document, item.down, level + 1)
    }

/**
 * Reads EPUB and MOBI with MuPDF, which lays their text out in pages: nothing of a book is run and nothing it points
 * to outside itself is fetched. A few books are kept open and one call runs at a time.
 */
@Suppress("TooManyFunctions") // one function for each thing the port asks of a document
internal class MuPdfDocuments(private val notes: OpeningNotes) :
    ReflowDocuments,
    AutoCloseable {
    private val open = linkedMapOf<String, Book>()
    private val specs = mutableMapOf<String, ReflowSpec>()
    private val guard = Mutex()

    private fun close(path: String) {
        open.remove(path)?.document?.destroy()
    }

    private fun bookOf(path: String): Book {
        val file = File(path)
        val spec = specs[path] ?: DEFAULT_SPEC
        val kept = open.remove(path)
        val book = if (kept != null && kept.version == Book.Version(file) && kept.spec == spec) {
            kept
        } else {
            kept?.document?.destroy()
            notes.noting(file) { open(file, spec) }
        }
        open[path] = book
        while (open.size > OPEN_BOOKS) close(open.keys.first())
        return book
    }

    private suspend fun <T> with(path: String, block: (Book) -> T): T = withContext(Dispatchers.IO) {
        guard.withLock { block(bookOf(path)) }
    }

    override suspend fun layout(path: String, spec: ReflowSpec) = guard.withLock {
        specs[path] = spec
    }

    override suspend fun pageSizes(path: String): List<PageSize> =
        with(path) { book -> List(book.pages) { PageSize(book.spec.width, book.spec.height) } }

    override suspend fun outline(path: String): List<OutlineEntry> =
        with(path) { entriesOf(it.document, it.document.loadOutline(), 0) }

    override suspend fun glyphs(path: String, page: Int): List<Glyph> = with(path) { glyphsOf(it.document, page - 1) }

    override suspend fun draw(path: String, page: Int, scale: Double, area: PixelArea?): PageImage =
        with(path) { render(it, page, scale, area) }

    override suspend fun title(path: String): String? =
        with(path) { mobiNotes(File(path)).title ?: it.document.getMetaData(Document.META_INFO_TITLE) }

    override suspend fun author(path: String): String? =
        with(path) { mobiNotes(File(path)).author ?: it.document.getMetaData(Document.META_INFO_AUTHOR) }

    override suspend fun positionOf(path: String, page: Int): TextPosition = with(path) { book ->
        val location = book.document.locationFromPageNumber(page - 1)
        val first = book.startOf(location.chapter)
        TextPosition(location.chapter, (first until first + location.page).sumOf { book.lengthOf(it) })
    }

    override suspend fun pageOf(path: String, position: TextPosition): Int = with(path) { book ->
        val chapter = position.chapter.coerceIn(0, book.document.countChapters() - 1)
        val first = book.startOf(chapter)
        val last = first + max(book.document.countPages(chapter), 1) - 1
        var before = 0
        var index = first
        while (index < last && before + book.lengthOf(index) <= position.offset) before += book.lengthOf(index++)
        index.coerceIn(0, book.pages - 1) + 1
    }

    override suspend fun release(path: String) = guard.withLock {
        close(path)
        specs.remove(path)
        Unit
    }

    override fun close() {
        open.keys.toList().forEach(::close)
    }
}
