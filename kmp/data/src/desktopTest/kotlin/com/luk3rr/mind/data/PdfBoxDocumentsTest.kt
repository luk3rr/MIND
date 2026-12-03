/*
 * Filename: PdfBoxDocumentsTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.reader.PixelArea
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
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

    @Test
    fun theBookmarksAreReadInOrderWithTheirDepth() = runBlocking {
        val file = File(Files.createTempDirectory("outline").toFile(), "bookmarks.pdf")
        PDDocument().use { document ->
            val pages = List(3) { PDPage().also(document::addPage) }
            fun entry(name: String, page: Int) = PDOutlineItem().apply {
                title = name
                setDestination(pages[page - 1])
            }
            val chapter = entry("Capítulo", 1).apply { addLast(entry("Seção", 2)) }
            document.documentCatalog.documentOutline = PDDocumentOutline().apply {
                addLast(chapter)
                addLast(PDOutlineItem().apply { title = "Sem destino" })
                addLast(entry("Fim", 3))
            }
            document.save(file)
        }
        assertEquals(
            listOf(OutlineEntry("Capítulo", 1, 0), OutlineEntry("Seção", 2, 1), OutlineEntry("Fim", 3, 0)),
            documents.outline(file.path),
        )
        assertEquals(emptyList(), documents.outline(pdf("three-pages")))
    }
}
