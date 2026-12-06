/*
 * Filename: OcrTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.ingestion.ExtractionException
import java.io.File
import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun pdf(name: String) = File("../fixtures/pdfs/$name.pdf").readBytes()

private fun plain(text: String) =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "")

/** The OCR, with an engine of the script and with the real one. */
class OcrTest {
    private fun read(name: String, ocr: OcrEngine) = readPdf(pdf(name), ocr) { _, _ -> }

    @Test
    fun pagesWithoutTextGoToTheEngineAndItsConfidenceIsAveraged() {
        var asked = 0
        val result = read("blank") {
            asked += 1
            OcrPage("texto reconhecido na página", if (asked == 1) 90.0 else 70.0)
        }
        assertEquals(2, asked)
        assertEquals(80.0, result.ocrConfidence)
        assertEquals(listOf(1, 2), result.segments.map { it.page })
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun pagesWithTextAreNotSentToTheEngine() {
        assertNull(read("long") { error("not asked") }.ocrConfidence)
    }

    @Test
    fun anEngineThatReadsNothingFailsAPdfWithNoOtherText() {
        val failure = assertFailsWith<ExtractionException> { read("blank") { OcrPage("", 0.0) } }
        assertEquals(ErrorCode.EXTRACTION_FAILED, failure.code)
        assertEquals("O OCR não reconheceu nenhum texto neste PDF.", failure.message)
    }

    @Test
    fun theTesseractOfTheAppReadsAScannedPage() {
        val folder = scratchFolder("tessdata")
        val ocr = TesseractOcr(folder)
        val result = read("scanned", ocr)
        val text = plain(result.segments.joinToString(" ") { it.text })
        for (term in listOf("fotossintese", "luz", "energia", "cloroplastos")) assertTrue(term in text, text)
        assertEquals(1, result.pageCount)
        assertTrue(checkNotNull(result.ocrConfidence) > 60.0)
        // The same engine reads a second document.
        assertEquals(1, read("scanned", ocr).pageCount)
        // Closing ends the engine; closing again does nothing, and a later page starts it again.
        ocr.close()
        ocr.close()
        assertEquals(1, read("scanned", ocr).pageCount)
        ocr.close()
        folder.deleteRecursively()
    }

    @Test
    fun closingAnEngineThatNeverStartedDoesNothing() {
        val folder = scratchFolder("tessdata-idle")
        TesseractOcr(folder).close()
        folder.deleteRecursively()
    }
}
