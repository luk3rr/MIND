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
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.text.PDFTextStripper
import java.io.IOException

/** A page with fewer characters than this has no text of its own: it is an image. */
private const val MIN_PAGE_CHARS = 20

/** How many glyph heights of room between two lines open a paragraph. */
private const val PARAGRAPH_GAP = 3f
private const val CORRUPTED = "O PDF está corrompido ou não pôde ser aberto."
private const val LOCKED = "O PDF está protegido por senha."
private const val OCR_UNAVAILABLE = "Nenhum texto foi encontrado: o PDF parece escaneado e o OCR não está disponível."

private fun refusal(message: String, cause: Throwable): ExtractionException =
    ExtractionException(ErrorCode.EXTRACTION_FAILED, message).apply { initCause(cause) }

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

/** Extracts the text of every page. Scanned pages are left out: there is no OCR yet. */
internal fun readPdf(bytes: ByteArray, progress: (Double, String) -> Unit): Extraction = open(bytes).use { document ->
    val total = document.numberOfPages
    val segments = mutableListOf<Segment>()
    var blank = 0
    for (number in 1..total) {
        val text = pageText(document, number)
        if (text.length < MIN_PAGE_CHARS) blank += 1
        if (text.isNotEmpty()) segments += Segment(text, page = number)
        progress(number.toDouble() / total, "página $number de $total")
    }
    if (segments.isEmpty()) throw ExtractionException(ErrorCode.OCR_UNAVAILABLE, OCR_UNAVAILABLE)
    val warnings = if (blank >
        0
    ) {
        listOf("$blank página(s) sem texto foram ignoradas (OCR indisponível).")
    } else {
        emptyList()
    }
    Extraction(segments, pageCount = total, warnings = warnings)
}
