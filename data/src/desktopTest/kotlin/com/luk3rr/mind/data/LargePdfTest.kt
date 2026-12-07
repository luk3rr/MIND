/*
 * Filename: LargePdfTest.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val BOOK_MEGABYTES = 256
private const val SMALL_HEAP_MEGABYTES = 96
private const val WAIT_SECONDS = 120L

/** Runs in a process of its own with a small heap: opens a PDF, reads its pages and draws the first one. */
object LargePdfProbe {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val path = arguments.single()
        val documents = PdfBoxDocuments()
        val sizes = runBlocking { documents.pageSizes(path) }
        val drawn = runBlocking { documents.draw(path, 1, 0.5) }
        documents.close()
        println("pages=${sizes.size} drawn=${drawn.png.size > 0}")
        exitProcess(0)
    }
}

class LargePdfTest {
    @Test
    fun theSyntheticBookHasTheSizeOfAScannedOne() {
        val book = File(scratchFolder("large-pdf"), "book.pdf")
        writeSyntheticPdf(book, pages = 4, junkMegabytes = BOOK_MEGABYTES, title = "Synthetic")
        assertTrue(book.length() > BOOK_MEGABYTES.toLong() * 1_000_000)
        val documents = PdfBoxDocuments()
        assertEquals(4, runBlocking { documents.pageSizes(book.path) }.size)
        assertEquals("Synthetic", runBlocking { documents.title(book.path) })
        documents.close()
    }

    @Test
    fun aBookLargerThanTheHeapOpensAndDrawsItsFirstPage() {
        val book = File(scratchFolder("large-pdf-heap"), "book.pdf")
        writeSyntheticPdf(book, pages = 4, junkMegabytes = BOOK_MEGABYTES)
        val java = File(System.getProperty("java.home"), "bin/java").path
        val process = ProcessBuilder(
            java,
            "-Xmx${SMALL_HEAP_MEGABYTES}m",
            "-Djava.awt.headless=true",
            "-cp",
            System.getProperty("java.class.path"),
            LargePdfProbe::class.java.name,
            book.path,
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertTrue(process.waitFor(WAIT_SECONDS, TimeUnit.SECONDS), "the probe ends")
        assertEquals(0, process.exitValue(), output)
        assertTrue("pages=4 drawn=true" in output, output)
    }
}
