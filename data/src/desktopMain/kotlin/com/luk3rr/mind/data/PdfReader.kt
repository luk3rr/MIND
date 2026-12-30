/*
 * Filename: PdfReader.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.ingestion.Extraction
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.ingestion.Segment
import com.luk3rr.mind.core.ingestion.reflowParagraphs
import com.luk3rr.mind.core.reader.safeScale
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import java.io.IOException

/** A page with fewer characters than this has no text of its own: it is an image. */
private const val MIN_PAGE_CHARS = 20

/** How many glyph heights of room between two lines open a paragraph. */
private const val PARAGRAPH_GAP = 3f

/** The resolution a scanned page is drawn in for the OCR. */
private const val OCR_DPI = 200.0
private const val POINTS_PER_INCH = 72.0

/** The resolution a page is pictured at to be read, lower for a page so large that the picture would not fit. */
internal fun ocrDpi(document: PDDocument, page: Int): Float {
    val box = document.getPage(page - 1).cropBox
    val points = box.width.toDouble() * box.height
    return (safeScale(OCR_DPI / POINTS_PER_INCH, points) * POINTS_PER_INCH).toFloat()
}
private const val NOTHING_RECOGNIZED = "O OCR não reconheceu nenhum texto neste PDF."
private const val CORRUPTED = "O PDF está corrompido ou não pôde ser aberto."
private const val LOCKED = "O PDF está protegido por senha."
private const val OCR_UNAVAILABLE = "Nenhum texto foi encontrado: o PDF parece escaneado e o OCR não está disponível."

private fun refusal(message: String, cause: Throwable): ExtractionException =
    ExtractionException(ErrorCode.EXTRACTION_FAILED, message, cause)

private fun open(bytes: ByteArray): PDDocument = try {
    Loader.loadPDF(bytes)
} catch (failure: InvalidPasswordException) {
    throw refusal(LOCKED, failure)
} catch (failure: IOException) {
    throw refusal(CORRUPTED, failure)
}

private fun pageText(document: PDDocument, number: Int): String {
    val stripper = PDFTextStripper().apply {
        lineSeparator = "\n"
        paragraphStart = ""
        // A blank line after each paragraph the page shows, which the reflow keeps apart.
        paragraphEnd = "\n"
        // The default takes ordinary line spacing for a new paragraph.
        dropThreshold = PARAGRAPH_GAP
        startPage = number
        endPage = number
    }
    return reflowParagraphs(stripper.getText(document))
}

/** What the pages read so far gave. */
private class Pages {
    val segments = mutableListOf<Segment>()
    val confidences = mutableListOf<Double>()

    /** Pages with no text of their own that nothing could read. */
    var blank = 0
}

private fun readPage(document: PDDocument, number: Int, ocr: OcrEngine?, pages: Pages) {
    var text = pageText(document, number)
    if (text.length < MIN_PAGE_CHARS) {
        if (ocr == null) {
            pages.blank += 1
        } else {
            val image = PDFRenderer(document).renderImageWithDPI(number - 1, ocrDpi(document, number), ImageType.GRAY)
            val recognized = ocr.recognize(image)
            text = reflowParagraphs(recognized.text)
            if (text.isNotEmpty()) pages.confidences += recognized.confidence
        }
    }
    if (text.isNotEmpty()) pages.segments += Segment(text, page = number)
}

private fun resultOf(pages: Pages, total: Int, ocr: OcrEngine?): Extraction {
    if (pages.segments.isEmpty()) {
        if (ocr == null) throw ExtractionException(ErrorCode.OCR_UNAVAILABLE, OCR_UNAVAILABLE)
        throw ExtractionException(ErrorCode.EXTRACTION_FAILED, NOTHING_RECOGNIZED)
    }
    val warnings = if (pages.blank > 0) {
        listOf("${pages.blank} página(s) sem texto foram ignoradas (OCR indisponível).")
    } else {
        emptyList()
    }
    val confidence = pages.confidences.takeIf { it.isNotEmpty() }?.average()
    return Extraction(pages.segments, pageCount = total, ocrConfidence = confidence, warnings = warnings)
}

/** Extracts the text of every page, reading scanned pages through [ocr] when there is one. */
internal fun readPdf(bytes: ByteArray, ocr: OcrEngine?, progress: (Double, String) -> Unit): Extraction =
    open(bytes).use { document ->
        val total = document.numberOfPages
        val pages = Pages()
        for (number in 1..total) {
            readPage(document, number, ocr, pages)
            progress(number.toDouble() / total, "página $number de $total")
        }
        resultOf(pages, total, ocr)
    }
