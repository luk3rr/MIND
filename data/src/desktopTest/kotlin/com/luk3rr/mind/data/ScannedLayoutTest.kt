/*
 * Filename: ScannedLayoutTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.reader.pageLayout
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.File
import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun pdf(name: String) = File("../fixtures/pdfs/$name.pdf").path

private fun plain(text: String) =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "")

/** An engine that answers with set words and counts how many pages it was asked to read. */
private class CountingEngine(private val found: List<OcrWord>) : OcrEngine {
    var asked = 0

    override fun recognize(image: BufferedImage) = OcrPage("", 0.0)

    override fun words(image: BufferedImage): List<OcrWord> {
        asked += 1
        return found
    }
}

/** The characters of a page that is a picture, read when they are asked for to select text. */
class ScannedLayoutTest {
    private val words = listOf(
        OcrWord("Luz", 200.0, 400.0, 150.0, 50.0, 1),
        OcrWord("solar", 400.0, 400.0, 250.0, 50.0, 1),
        OcrWord("Energia", 200.0, 500.0, 350.0, 50.0, 2),
    )

    @Test
    fun theWordsOfTheOcrBecomeCharactersWithBoxesInPoints() {
        val glyphs =
            glyphsOf(
                words.map {
                    OcrWord(it.text, it.x * 0.36, it.y * 0.36, it.width * 0.36, it.height * 0.36, it.line)
                },
            )
        val lines = pageLayout(glyphs)
        assertEquals(listOf("Luz solar", "Energia"), lines.map { it.text })
        assertEquals(10, lines.first().edges.size)
        assertTrue(lines.first().edges.zipWithNext().all { (before, after) -> after >= before })
    }

    @Test
    fun aPageWithTextIsNeverSentToTheEngine() = runBlocking {
        val engine = CountingEngine(words)
        val documents = PdfBoxDocuments(engine, OcrCache(scratchFolder("ocr-cache")))
        val layout = documents.layoutGlyphs(pdf("long"), 1)
        assertFalse(layout.recognized)
        assertEquals(0, engine.asked)
        documents.close()
    }

    @Test
    fun aPageThatIsAPictureIsReadOnceAndThenComesFromTheCache() = runBlocking {
        val folder = scratchFolder("ocr-cache")
        val first = CountingEngine(words)
        PdfBoxDocuments(first, OcrCache(folder)).use { documents ->
            val layout = documents.layoutGlyphs(pdf("scanned"), 1)
            assertTrue(layout.recognized)
            assertEquals(1, first.asked)
            assertEquals(layout.glyphs.size, documents.layoutGlyphs(pdf("scanned"), 1).glyphs.size)
            assertEquals(1, first.asked, "the second reading comes from the cache")
        }
        val another = CountingEngine(emptyList())
        PdfBoxDocuments(another, OcrCache(folder)).use { documents ->
            assertTrue(documents.layoutGlyphs(pdf("scanned"), 1).recognized)
            assertEquals(0, another.asked, "a new start still has it")
        }
    }

    @Test
    fun aDamagedCacheFileIsReadAgain() = runBlocking {
        val folder = scratchFolder("ocr-cache")
        PdfBoxDocuments(CountingEngine(words), OcrCache(folder)).use { it.layoutGlyphs(pdf("scanned"), 1) }
        folder.walkTopDown().filter { it.extension == "json" }.forEach { it.writeText("{ not json") }
        val engine = CountingEngine(words)
        PdfBoxDocuments(engine, OcrCache(folder)).use { assertTrue(it.layoutGlyphs(pdf("scanned"), 1).recognized) }
        assertEquals(1, engine.asked)
    }

    @Test
    fun aPageTheEngineReadsNothingFromKeepsItsOwnCharacters() = runBlocking {
        PdfBoxDocuments(CountingEngine(emptyList()), OcrCache(scratchFolder("ocr-cache"))).use {
            assertFalse(it.layoutGlyphs(pdf("blank"), 1).recognized)
        }
    }

    @Test
    fun aFolderThatCannotBeWrittenToIsNotReadAndNothingIsSaved() = runBlocking {
        val folder = scratchFolder("ocr-cache")
        val engine = CountingEngine(words)
        PdfBoxDocuments(engine, OcrCache(folder)).use {
            assertFalse(it.layoutGlyphs(pdf("scanned"), 1, recognize = false).recognized)
        }
        assertEquals(0, engine.asked)
        assertTrue(folder.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun withoutAnEngineThePageIsLeftAsItIs() = runBlocking {
        PdfBoxDocuments().use { assertFalse(it.layoutGlyphs(pdf("scanned"), 1).recognized) }
    }

    @Test
    fun theTesseractOfTheAppPlacesTheWordsOfAScannedPage() = runBlocking {
        val engine = TesseractOcr(scratchFolder("tessdata"))
        PdfBoxDocuments(engine, OcrCache(scratchFolder("ocr-cache"))).use { documents ->
            val size = documents.pageSizes(pdf("scanned")).single()
            val layout = documents.layoutGlyphs(pdf("scanned"), 1)
            assertTrue(layout.recognized)
            val lines = pageLayout(layout.glyphs)
            val text = plain(lines.joinToString(" ") { it.text })
            for (term in listOf("fotossintese", "luz", "energia", "cloroplastos")) assertTrue(term in text, text)
            for (line in lines) {
                assertTrue(line.y >= 0 && line.y + line.height <= size.height + 1, "$line")
                assertTrue(line.edges.first() >= 0 && line.edges.last() <= size.width + 1, "$line")
                assertEquals(line.text.length + 1, line.edges.size)
            }
        }
    }
}
