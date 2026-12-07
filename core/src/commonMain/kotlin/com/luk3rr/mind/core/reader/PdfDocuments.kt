/*
 * Filename: PdfDocuments.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reader

import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageSize

/** One character of a page, with its box (none for the space between words or lines) and the number of its line. */
data class Glyph(val ch: String, val box: PageBox?, val line: Int)

/** The characters a page gave for selecting text, and whether they were read from its picture. */
data class LayoutGlyphs(val glyphs: List<Glyph>, val recognized: Boolean)

/** A part of the drawn page, in pixels of the page drawn at the scale asked for. */
data class PixelArea(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * Reads the PDF files of a platform. Pages start at 1 and exist; a file that cannot be read is refused with an
 * `ExtractionException`.
 */
interface PdfDocuments {
    /** The size of every page. */
    suspend fun pageSizes(path: String): List<PageSize>

    /** The table of contents of the file, in the order of the document, without the entries that point nowhere. */
    suspend fun outline(path: String): List<OutlineEntry>

    /** The characters of a page in reading order; the end of a line is a space without a box. */
    suspend fun glyphs(path: String, page: Int): List<Glyph>

    /**
     * The characters of a page as [glyphs], and when the page has no text of its own and the platform can read it from
     * the picture, the characters that reading found, unless [recognize] is `false` (what is read is kept in files, so
     * a folder the app may not write to does not read pictures). Search and quotes never use it: it can be slow.
     */
    suspend fun layoutGlyphs(path: String, page: Int, recognize: Boolean = true): LayoutGlyphs =
        LayoutGlyphs(glyphs(path, page), false)

    /** A page drawn at [scale] pixels per point: all of it, or only [area]. */
    suspend fun draw(path: String, page: Int, scale: Double, area: PixelArea? = null): PageImage

    /** The title in the metadata of the file, which may be blank; `null` where the platform does not read it. */
    suspend fun title(path: String): String? = null

    /** The author the metadata of the document gives, if any. */
    suspend fun author(path: String): String? = null

    /** Lets go of the file: the documents kept open for [path] are closed, so the file can be changed or removed. */
    suspend fun release(path: String) = Unit
}
