/*
 * Filename: MuPdfDocumentsDeviceTest.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.luk3rr.mind.core.reader.PageColors
import com.luk3rr.mind.core.reader.ReflowSpec
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.time.measureTime

private val PHONE = ReflowSpec(360.0, 640.0, 14.0, PageColors(text = 0xE0E0E0, background = 0x101418))

/** The native engine of EPUB on a device: it opens, draws and finds its way in an invented book. */
@RunWith(AndroidJUnit4::class)
class MuPdfDocumentsDeviceTest {
    private val folder = File(
        ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir,
        "mupdf-test",
    ).apply {
        deleteRecursively()
        mkdirs()
    }
    private val documents = MuPdfDocuments(OpeningNotes(File(folder, "opening")))

    @After
    fun clean() {
        documents.close()
        folder.deleteRecursively()
    }

    @Test
    fun aBigBookOpensQuicklyIsDrawnInTheThemeAndKeepsItsPlaces() = runBlocking {
        val filler = ByteArray(5 shl 20).also { java.util.Random(7).nextBytes(it) }
        val book = fictitiousEpub(
            File(folder, "big.epub"),
            chapters = 300,
            paragraphs = 30,
            extra = mapOf("OEBPS/filler.bin" to filler),
        ).path
        documents.layout(book, PHONE)
        var pages = 0
        var first: ByteArray? = null
        val opened = measureTime {
            pages = documents.pageSizes(book).size
            first = documents.draw(book, 1, 3.0).png
        }
        val turned = measureTime { documents.draw(book, 2, 3.0) }
        println("mupdf: $pages pages, first $opened, turn $turned")
        val bitmap = BitmapFactory.decodeByteArray(first, 0, first!!.size)
        assertEquals(PHONE.colors.background, bitmap.getPixel(1, 1) and 0xFFFFFF)
        assertEquals(BOOK_TITLE, documents.title(book))
        assertEquals(300, documents.outline(book).size)
        val position = documents.positionOf(book, pages / 2)
        assertEquals(pages / 2, documents.pageOf(book, position))
        for (page in 1..pages step 40) documents.draw(book, page, 3.0)
        assertTrue("first page in $opened", opened.inWholeMilliseconds < 6_000)
        assertTrue("page turned in $turned", turned.inWholeMilliseconds < 300)
    }

    @Test
    fun aMobiOpensWithItsTitleAndItsHeadingsAsTheTableOfContents() = runBlocking {
        val book = fictitiousMobi(File(folder, "book.mobi")).path
        documents.layout(book, PHONE)
        assertTrue(documents.pageSizes(book).size > 3)
        assertEquals(BOOK_TITLE, documents.title(book))
        assertEquals(3, documents.outline(book).size)
        assertTrue(documents.draw(book, 1, 3.0).png.isNotEmpty())
    }
}
