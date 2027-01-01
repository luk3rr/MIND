/*
 * Filename: MuPdfDocumentsTest.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.reader.Glyph
import com.luk3rr.mind.core.reader.PageColors
import com.luk3rr.mind.core.reader.PixelArea
import com.luk3rr.mind.core.reader.ReflowSpec
import com.luk3rr.mind.core.reader.TextPosition
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.ServerSocket
import java.net.SocketTimeoutException
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.measureTime

private val NIGHT = PageColors(text = 0xE0E0E0, background = 0x101418)
private val DAY = PageColors(text = 0x000000, background = 0xFFFFFF)
private val SCREENS = listOf(
    ReflowSpec(450.0, 600.0, 12.0, DAY),
    ReflowSpec(300.0, 520.0, 18.0, DAY),
    ReflowSpec(700.0, 500.0, 10.0, NIGHT),
)

private fun textOf(glyphs: List<Glyph>) = glyphs.joinToString("") { it.ch }

/** The letters alone: where the lines break does not change them. */
private fun letters(text: String) = text.filterNot { it.isWhitespace() || it == '-' || it == '\u00AD' }

@Suppress("TooManyFunctions") // one test per behaviour
class MuPdfDocumentsTest {
    private val folder = scratchFolder("mupdf")
    private val documents = MuPdfDocuments(OpeningNotes(File(folder, "opening")))
    private val book by lazy { fictitiousEpub(File(folder, "book.epub")).path }

    @AfterTest
    fun close() = documents.close()

    private suspend fun refusal(file: File): ErrorCode =
        assertFailsWith<ExtractionException> { documents.pageSizes(file.path) }.code

    private suspend fun wholeText(path: String) =
        (1..documents.pageSizes(path).size).map { textOf(documents.glyphs(path, it)) }.joinToString("")

    @Test
    fun aBookIsReadInPagesOfTheSizeAskedFor() = runBlocking {
        documents.layout(book, SCREENS[1])
        val sizes = documents.pageSizes(book)
        assertTrue(sizes.size > 3, "${sizes.size} pages")
        assertTrue(sizes.all { it.width == 300.0 && it.height == 520.0 })
        assertEquals(BOOK_TITLE to BOOK_AUTHOR, documents.title(book) to documents.author(book))
        val page = documents.draw(book, 1, 2.0)
        assertEquals(600 to 1040, page.width to page.height)
        val part = documents.draw(book, 1, 2.0, PixelArea(40, 60, 200, 80))
        val image = ImageIO.read(part.png.inputStream())
        assertEquals(200 to 80, image.width to image.height)
    }

    @Test
    fun theTextIsTheSameAndAPlaceIsFoundAgainInEveryLayout() = runBlocking {
        documents.layout(book, SCREENS[0])
        val text = letters(wholeText(book))
        val page = documents.pageSizes(book).size / 2
        val position = documents.positionOf(book, page)
        val top = letters(textOf(documents.glyphs(book, page))).take(40)
        assertTrue(top.isNotEmpty())
        for (screen in SCREENS) {
            documents.layout(book, screen)
            assertEquals(text, letters(wholeText(book)))
            val found = documents.pageOf(book, position)
            assertTrue(
                top.take(20) in
                    letters(textOf(documents.glyphs(book, found)) + textOf(documents.glyphs(book, found + 1))),
            )
            val again = documents.positionOf(book, found)
            assertEquals(position.chapter, again.chapter)
            assertTrue(again.offset <= position.offset, "$again after $position")
        }
        documents.layout(book, SCREENS[0])
        assertEquals(page, documents.pageOf(book, position))
        assertEquals(1, documents.pageOf(book, TextPosition(-1, 0)))
        assertEquals(documents.pageSizes(book).size, documents.pageOf(book, TextPosition(9, Int.MAX_VALUE)))
    }

    @Test
    fun theThemeColorsThePageAndItsText() = runBlocking {
        documents.layout(book, SCREENS[0].copy(colors = NIGHT))
        val image = ImageIO.read(documents.draw(book, 1, 1.0).png.inputStream())
        val colors = (0 until image.width).flatMap { x ->
            (0 until image.height).map { image.getRGB(x, it) and 0xFFFFFF }
        }
        assertEquals(NIGHT.background, image.getRGB(1, 1) and 0xFFFFFF)
        assertTrue(colors.any { it == NIGHT.text }, "no text in the color of the theme")
        assertTrue(colors.none { it == 0x000000 }, "black text left on a dark page")
    }

    @Test
    fun theTableOfContentsPointsAtThePageOfEachPart() = runBlocking {
        documents.layout(book, SCREENS[0])
        val outline = documents.outline(book)
        assertEquals(listOf("Part 1", "Part 2", "Part 3"), outline.map { it.title })
        assertEquals(OutlineEntry("Part 1", 1, 0), outline.first())
        for (entry in outline) assertTrue(textOf(documents.glyphs(book, entry.page)).startsWith(entry.title))
    }

    @Test
    fun aMobiIsReadAsAnEpubIsWithAnOutlineMadeOfItsHeadings() = runBlocking {
        val mobi = fictitiousMobi(File(folder, "book.mobi")).path
        documents.layout(mobi, SCREENS[0])
        assertTrue(documents.pageSizes(mobi).size > 3)
        assertEquals(BOOK_TITLE to BOOK_AUTHOR, documents.title(mobi) to documents.author(mobi))
        assertEquals(listOf("Part 1", "Part 2", "Part 3"), documents.outline(mobi).map { it.title })
        val text = letters(wholeText(mobi))
        assertTrue("Paragraph40ofpart3" in text && "café" in text && "ação" in text, text.take(200))
        val page = documents.pageSizes(mobi).size / 2
        val position = documents.positionOf(mobi, page)
        documents.layout(mobi, SCREENS[1])
        documents.layout(mobi, SCREENS[0])
        assertEquals(page, documents.pageOf(mobi, position))
    }

    @Test
    fun nothingOfAHostileBookRunsAndNothingItPointsAtIsFetched() = runBlocking {
        ServerSocket(0).use { server ->
            val address = "http://127.0.0.1:${server.localPort}"
            val outside = File(folder, "outside.txt").apply { writeText("SECRET") }
            val hostile = fictitiousEpub(
                File(folder, "hostile.epub"),
                chapters = 1,
                paragraphs = 2,
                before = "<script>document.write('SCRIPTRAN')</script>" +
                    """<link rel="stylesheet" href="$address/a.css"/><img src="$address/a.png" alt="remote"/>""" +
                    """<iframe src="$address/frame"></iframe><object data="../../${outside.name}"></object>""" +
                    """<img src="../../../${outside.name}" alt="local"/>""",
            )
            val text = wholeText(hostile.path)
            documents.draw(hostile.path, 1, 1.0)
            assertTrue("Paragraph" in text)
            assertTrue("SCRIPTRAN" !in text && "SECRET" !in text, text)
            server.soTimeout = 500
            assertFailsWith<SocketTimeoutException> { server.accept() }
            Unit
        }
    }

    @Test
    fun protectedAndBrokenBooksAreRefusedWithTheirReason() = runBlocking {
        fun encrypted(algorithm: String) =
            """<encryption><EncryptionMethod Algorithm="$algorithm"/></encryption>""".encodeToByteArray()
        val locked = fictitiousEpub(
            File(folder, "locked.epub"),
            extra = mapOf("META-INF/encryption.xml" to encrypted("http://www.w3.org/2001/04/xmlenc#aes128-cbc")),
        )
        assertEquals(ErrorCode.PDF_PROTECTED, refusal(locked))
        val fonts = fictitiousEpub(
            File(folder, "fonts.epub"),
            extra = mapOf("META-INF/encryption.xml" to encrypted("http://www.idpf.org/2008/embedding")),
        )
        assertTrue(documents.pageSizes(fonts.path).isNotEmpty())
        val mobi = fictitiousMobi(File(folder, "locked.mobi"), encryption = 2)
        assertEquals(ErrorCode.PDF_PROTECTED, refusal(mobi))
        val broken = File(folder, "broken.epub").apply { writeText("not a book") }
        assertEquals(ErrorCode.EXTRACTION_FAILED, refusal(broken))
        val bomb = fictitiousEpub(
            File(folder, "bomb.epub"),
            extra = mapOf("OEBPS/c1.xhtml" to ByteArray(33 shl 20) { ' '.code.toByte() }),
        )
        assertEquals(ErrorCode.EXTRACTION_FAILED, refusal(bomb))
    }

    @Test
    fun aBookThatBroughtTheAppDownIsNotTriedAgainAndNoBookIsChanged() = runBlocking {
        val file = File(book)
        val before = file.readBytes()
        val notes = OpeningNotes(File(folder, "notes"))
        // What is left of a fault of the engine: the note, never removed.
        File(folder, "notes").mkdirs()
        var note: File? = null
        notes.noting(file) { note = File(folder, "notes").listFiles()!!.single() }
        note!!.createNewFile()
        MuPdfDocuments(notes).use {
            assertFailsWith<ExtractionException> { it.pageSizes(file.path) }
        }
        documents.pageSizes(book)
        documents.release(book)
        assertTrue(before.contentEquals(file.readBytes()))
        assertEquals(0, File(folder, "opening").list().orEmpty().size)
    }

    /** NFR-2: a book of about 5 MB shows its first page in 3 s, and turning a page takes no more than 300 ms. */
    @Test
    fun aBigBookIsQuickToOpenAndToTurn() = runBlocking {
        val filler = ByteArray(4 shl 20).also { java.util.Random(7).nextBytes(it) }
        val big = fictitiousEpub(
            File(folder, "big.epub"),
            chapters = 300,
            paragraphs = 30,
            extra = mapOf("OEBPS/filler.bin" to filler),
        )
        assertTrue(big.length() > 4 shl 20)
        documents.layout(big.path, SCREENS[0])
        val opened = measureTime {
            documents.pageSizes(big.path)
            documents.draw(big.path, 1, 2.0)
        }
        val turned = measureTime { documents.draw(big.path, 2, 2.0) }
        println("mupdf: ${documents.pageSizes(big.path).size} pages, first $opened, turn $turned")
        assertTrue(opened.inWholeMilliseconds < 3_000, "$opened")
        assertTrue(turned.inWholeMilliseconds < 300, "$turned")
    }
}
