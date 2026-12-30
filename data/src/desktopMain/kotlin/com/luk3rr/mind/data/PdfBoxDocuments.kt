/*
 * Filename: PdfBoxDocuments.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.reader.Glyph
import com.luk3rr.mind.core.reader.LayoutGlyphs
import com.luk3rr.mind.core.reader.PdfDocuments
import com.luk3rr.mind.core.reader.PixelArea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import javax.imageio.ImageIO
import kotlin.math.ceil
import kotlin.math.max

private const val OPEN_DOCUMENTS = 3
private const val HALF_TURN = 180
private const val GLYPH_UNITS = 1000f
private const val USUAL_ASCENT = 0.8f
private const val USUAL_DESCENT = 0.2f
private const val TALLEST = 1.5f

/** A page of this many pixels more than its size says is only rounding. */
private const val ROUNDING = 0.001

private val LIGATURES = 'ﬀ'..'ﬆ'

private fun sizeOf(page: PDPage): PageSize {
    val box = page.cropBox
    val upright = page.rotation % HALF_TURN == 0
    val width = if (upright) box.width else box.height
    val height = if (upright) box.height else box.width
    return PageSize(width.toDouble(), height.toDouble())
}

/** How far above and below the baseline the letters of a font reach, in font sizes. */
private fun reach(position: TextPosition): Pair<Float, Float> {
    val descriptor = position.font.fontDescriptor
    val ascent = descriptor?.ascent?.div(GLYPH_UNITS)?.takeIf { it > 0 && it <= TALLEST } ?: USUAL_ASCENT
    val descent = descriptor?.descent?.div(-GLYPH_UNITS)?.takeIf { it > 0 && it < 1 } ?: USUAL_DESCENT
    return ascent to descent
}

private fun boxOf(position: TextPosition): PageBox {
    val (ascent, descent) = reach(position)
    val size = position.fontSizeInPt
    return PageBox(
        position.x.toDouble(),
        (position.y - ascent * size).toDouble(),
        position.width.toDouble(),
        ((ascent + descent) * size).toDouble(),
    )
}

/** Collects the characters of one page in the order the stripper writes them. */
private class GlyphStripper : PDFTextStripper() {
    val glyphs = mutableListOf<Glyph>()
    private var line = 1

    override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
        for (position in textPositions) {
            val box = boxOf(position)
            val raw = position.unicode ?: continue
            val letters = if (raw.any { it in LIGATURES }) nfkc(raw) else raw
            letters.forEach { glyphs += Glyph(it.toString(), box, line) }
        }
    }

    override fun writeWordSeparator() {
        glyphs += Glyph(" ", null, line)
    }

    override fun writeLineSeparator() {
        endLine()
    }

    fun endLine() {
        if (glyphs.lastOrNull()?.line == line) {
            glyphs += Glyph(" ", null, line)
            line += 1
        }
    }
}

/** The pixels a length of the page takes at a scale. */
private fun pixels(points: Double, scale: Double) = max(ceil(points * scale - ROUNDING).toInt(), 1)

private fun render(document: PDDocument, page: Int, scale: Double, area: PixelArea?): PageImage {
    val size = sizeOf(document.getPage(page - 1))
    val part = area ?: PixelArea(0, 0, pixels(size.width, scale), pixels(size.height, scale))
    val image = BufferedImage(part.width, part.height, BufferedImage.TYPE_INT_RGB)
    val graphics = image.createGraphics()
    try {
        graphics.background = Color.WHITE
        graphics.clearRect(0, 0, part.width, part.height)
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        graphics.translate(-part.left, -part.top)
        PDFRenderer(document).renderPageToGraphics(page - 1, graphics, scale.toFloat())
    } finally {
        graphics.dispose()
    }
    val png = ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    return PageImage(png, part.width, part.height)
}

/**
 * Opens the file itself: PDFBox reads the parts it needs when it needs them, so a book of hundreds of megabytes costs
 * little memory. The file stays open while the document is kept, which [PdfBoxDocuments.release] ends.
 */
private fun load(path: String): PDDocument = try {
    Loader.loadPDF(File(path))
} catch (failure: InvalidPasswordException) {
    throw ExtractionException(ErrorCode.PDF_PROTECTED, "O PDF está protegido por senha.", failure)
} catch (failure: IOException) {
    throw ExtractionException(ErrorCode.EXTRACTION_FAILED, "O PDF está corrompido ou não pôde ser aberto.", failure)
}

/** The resolution a scanned page is drawn in for the OCR, as in the import. */
private const val POINTS_PER_INCH = 72.0

/** A page with fewer characters than this has no text of its own: it is a picture. */
private const val MIN_PAGE_CHARS = 20

/** The characters of the words of a page as glyphs: a word shares its box among its letters, a space fills the gap. */
internal fun glyphsOf(words: List<OcrWord>): List<Glyph> {
    val glyphs = mutableListOf<Glyph>()
    words.forEachIndexed { at, word ->
        val step = word.width / word.text.length
        word.text.forEachIndexed { index, ch ->
            glyphs += Glyph(ch.toString(), PageBox(word.x + step * index, word.y, step, word.height), word.line)
        }
        glyphs += Glyph(" ", null, word.line)
        val next = words.getOrNull(at + 1)
        if (next != null && next.line != word.line) glyphs += Glyph(" ", null, word.line)
    }
    return glyphs
}

/** A file as it is on disk: a file that is changed is another document, so it is opened again. */
private data class Version(val path: String, val length: Long, val modified: Long) {
    constructor(file: File) : this(file.path, file.length(), file.lastModified())
}

/**
 * Reads and draws PDF files with PDFBox, keeping a few documents open; one call runs at a time. A page that is a
 * picture is read by [ocr] when its characters are asked for to select text, and its words are kept in [cache].
 */
@Suppress("TooManyFunctions") // one function for each thing the port asks of a document
internal class PdfBoxDocuments(private val ocr: OcrEngine? = null, private val cache: OcrCache? = null) :
    PdfDocuments,
    AutoCloseable {
    private val open = linkedMapOf<Version, PDDocument>()
    private val guard = Mutex()

    private fun closeOf(path: String, except: Version? = null) {
        open.keys.filter { it.path == path && it != except }.forEach { open.remove(it)?.close() }
    }

    private suspend fun <T> with(path: String, block: (PDDocument) -> T): T = withContext(Dispatchers.IO) {
        guard.withLock {
            val version = Version(File(path))
            closeOf(path, except = version)
            val document = open.remove(version) ?: load(path)
            open[version] = document
            while (open.size > OPEN_DOCUMENTS) open.remove(open.keys.first())?.close()
            block(document)
        }
    }

    /** How many documents are kept open. */
    internal val openCount: Int get() = open.size

    override suspend fun title(path: String): String? = with(path) { it.documentInformation?.title }

    override suspend fun author(path: String): String? = with(path) { it.documentInformation?.author }

    override suspend fun release(path: String) = withContext(Dispatchers.IO) {
        guard.withLock { closeOf(path) }
    }

    override suspend fun pageSizes(path: String) = with(path) { document -> document.pages.map(::sizeOf) }

    override suspend fun outline(path: String) = with(path, ::outlineOf)

    override suspend fun glyphs(path: String, page: Int) = with(path) { document ->
        val stripper = GlyphStripper().apply {
            startPage = page
            endPage = page
        }
        stripper.getText(document)
        stripper.endLine()
        stripper.glyphs.toList()
    }

    override suspend fun layoutGlyphs(path: String, page: Int, recognize: Boolean): LayoutGlyphs {
        val own = glyphs(path, page)
        val engine = ocr
        if (engine == null || !recognize ||
            own.count { it.ch.isNotBlank() } >= MIN_PAGE_CHARS
        ) {
            return LayoutGlyphs(own, false)
        }
        val file = File(path)
        val words = cache?.read(file, page) ?: recognize(engine, path, page).also { cache?.write(file, page, it) }
        return if (words.isEmpty()) LayoutGlyphs(own, false) else LayoutGlyphs(glyphsOf(words), true)
    }

    /** The words of a page read from its picture, in points; the picture is drawn with the document, read outside. */
    private suspend fun recognize(engine: OcrEngine, path: String, page: Int): List<OcrWord> {
        var dpi = 0f
        val image = with(path) {
            dpi = ocrDpi(it, page)
            PDFRenderer(it).renderImageWithDPI(page - 1, dpi, ImageType.GRAY)
        }
        val toPoints = POINTS_PER_INCH / dpi
        return withContext(Dispatchers.Default) {
            engine.words(image).map {
                OcrWord(
                    it.text,
                    it.x * toPoints,
                    it.y * toPoints,
                    it.width * toPoints,
                    it.height * toPoints,
                    it.line,
                )
            }
        }
    }

    override fun close() {
        runBlocking {
            guard.withLock {
                open.values.forEach { it.close() }
                open.clear()
            }
        }
        ocr?.close()
    }

    override suspend fun draw(path: String, page: Int, scale: Double, area: PixelArea?) =
        with(path) { render(it, page, scale, area) }
}
