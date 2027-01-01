/*
 * Filename: ReflowDocuments.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reader

/** The colors the pages of a flowing book are drawn in, as `0xRRGGBB`. */
data class PageColors(val text: Int, val background: Int)

/** How a flowing book is laid out: the size of a page in points, the size of the letter and the colors. */
data class ReflowSpec(val width: Double, val height: Double, val em: Double, val colors: PageColors)

/**
 * A place in the text that does not depend on the layout: the chapter, from 0, and how many characters of it come
 * before, counting neither spaces nor hyphens, which change with the lines.
 */
data class TextPosition(val chapter: Int, val offset: Int)

/** Flowing books (EPUB, MOBI) read as pages; what a page is comes from the last layout asked for the file. */
interface ReflowDocuments : PdfDocuments {
    /** Lays the book out again when [spec] differs from the one in use: its pages and their numbers change. */
    suspend fun layout(path: String, spec: ReflowSpec)

    /** Where the top of a page is in the text. */
    suspend fun positionOf(path: String, page: Int): TextPosition

    /** The page that shows a place of the text, in the layout in use. */
    suspend fun pageOf(path: String, position: TextPosition): Int
}
