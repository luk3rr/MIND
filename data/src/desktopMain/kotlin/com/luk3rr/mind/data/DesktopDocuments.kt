/*
 * Filename: DesktopDocuments.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.ingestion.MaterialExtractor
import com.luk3rr.mind.core.ingestion.WebPages
import java.io.File

/** The readers of the desktop; without [ocr] scanned pages are not read. */
internal fun desktopReader(ocr: OcrEngine?): MaterialExtractor = DocumentReader(
    mapOf(
        "docx" to ::readDocx,
        "pdf" to { bytes, progress -> readPdf(bytes, ocr, progress) },
        "url" to ::readPage,
    ),
    closing = ocr,
)

internal actual fun documentReader(dataDir: String): MaterialExtractor =
    desktopReader(TesseractOcr(File(dataDir, "tessdata")))

internal actual fun webPages(): WebPages = JvmWebPages

internal actual fun pdfDocuments(dataDir: String): com.luk3rr.mind.core.reader.PdfDocuments? = withFlowingBooks(
    PdfBoxDocuments(TesseractOcr(File(dataDir, "tessdata")), OcrCache(File(dataDir, "cache/ocr"))),
    dataDir,
)

internal actual fun bookFiles(dataDir: String): com.luk3rr.mind.core.acervo.BookFiles? = FolderBookFiles(dataDir)
