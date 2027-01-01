/*
 * Filename: FlowingBooksCheck.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File

/**
 * Draws a page made up in [folder] with the native engine of EPUB and MOBI, for `mind --self-test` to fail on an
 * installer that lacks it. Returns the size of the drawn page.
 */
suspend fun checkFlowingBooks(folder: File): String {
    val text = File(folder.apply { mkdirs() }, "self-test.html").apply { writeText("<p>MIND self test.</p>") }
    MuPdfDocuments(OpeningNotes(File(folder, "opening"))).use { documents ->
        check(documents.glyphs(text.path, 1).isNotEmpty()) { "no text in the page" }
        val page = documents.draw(text.path, 1, 1.0)
        return "${page.width}x${page.height}"
    }
}
