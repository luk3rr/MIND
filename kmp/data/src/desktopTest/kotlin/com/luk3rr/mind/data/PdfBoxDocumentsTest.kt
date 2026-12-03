/*
 * Filename: PdfBoxDocumentsTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.reader.PixelArea
import kotlinx.coroutines.runBlocking
import java.awt.Color
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private fun pdf(name: String) = File("../../fixtures/pdfs/$name.pdf").path

class PdfBoxDocumentsTest {
    private val documents = PdfBoxDocuments()

    @Test
    fun aPartOfAPageIsTheSameAsThatPartOfTheWholeDrawing() = runBlocking {
        val whole = ImageIO.read(documents.draw(pdf("three-pages"), 1, 2.0).png.inputStream())
        val area = PixelArea(80, 90, 240, 60)
        val part = ImageIO.read(documents.draw(pdf("three-pages"), 1, 2.0, area).png.inputStream())
        assertEquals(area.width to area.height, part.width to part.height)
        var inked = 0
        var different = 0
        for (x in 0 until area.width) {
            for (y in 0 until area.height) {
                if (part.getRGB(x, y) != Color.WHITE.rgb) inked += 1
                if (part.getRGB(x, y) != whole.getRGB(area.left + x, area.top + y)) different += 1
            }
        }
        assertTrue(inked > 0, "the line of text is in the part")
        assertTrue(different < inked / 10, "$different of $inked")
        assertEquals(Color.WHITE.rgb, whole.getRGB(whole.width - 1, whole.height - 1))
    }

    @Test
    fun aBrokenFileIsRefusedAndOnlyAFewDocumentsStayOpen() = runBlocking {
        val folder = Files.createTempDirectory("pdfbox").toFile()
        val broken = File(folder, "broken.pdf").apply { writeText("not a pdf") }
        val refused = assertFailsWith<ExtractionException> { documents.pageSizes(broken.path) }
        assertEquals(ErrorCode.EXTRACTION_FAILED, refused.code)
        val copies = (1..5).map { File(pdf("three-pages")).copyTo(File(folder, "$it.pdf")) }
        for (copy in copies + copies) assertEquals(3, documents.pageSizes(copy.path).size)
    }
}
