/*
 * Filename: ReaderScaleEngineTest.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.reader.safeScale
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.common.PDRectangle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

private const val MOST_PIXELS = 16_100_000L

/** The real engine draws made-up PDFs of unusual page sizes at the scales a dense screen asks for. */
class ReaderScaleEngineTest {
    @Test
    fun pagesOfAnySizeAreDrawnAtTheExtremesOfTheZoom() {
        val documents = PdfBoxDocuments()
        for ((width, height) in listOf(252f to 331f, 595f to 842f, 1600f to 2133f, 14_400f to 14_400f)) {
            val file = File(scratchFolder("reader-scale"), "page.pdf")
            PDDocument().use {
                it.addPage(PDPage(PDRectangle(width, height)))
                it.save(file)
            }
            for (asked in listOf(0.001, 0.1, 6.0, 60.0)) {
                val scale = safeScale(asked, width.toDouble() * height)
                val drawn = runBlocking { documents.draw(file.path, 1, scale) }
                assertTrue(
                    drawn.png.isNotEmpty() && drawn.width.toLong() * drawn.height <= MOST_PIXELS,
                    "$width@$asked",
                )
            }
        }
        documents.close()
    }
}
