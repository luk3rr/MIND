/*
 * Filename: AcervoFlowingTest.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.acervo.BookStatus
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.reader.PageColors
import com.luk3rr.mind.core.reader.ReflowSpec
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private val DAY = PageColors(0x000000, 0xFFFFFF)
private val DESKTOP = ReflowSpec(600.0, 800.0, 16.0, DAY)
private val PHONE = ReflowSpec(320.0, 560.0, 20.0, DAY)

private fun <T> Result<T>.value(): T {
    if (this is Result.Fail) throw AssertionError(error.toString())
    return (this as Result.Ok<T>).data
}

/** A flowing book through the catalog and its reader, with the real engine and database. */
class AcervoFlowingTest {
    private val data = scratchFolder("mind-flowing-data")
    private val library = scratchFolder("mind-flowing-library")
    private val root = library.absolutePath

    @AfterTest
    fun remove() {
        data.deleteRecursively()
        library.deleteRecursively()
    }

    private fun reopen(): CoreApi = MindCore.open(data.absolutePath, { NOW }, { 0 })

    private suspend fun open(): CoreApi = reopen().also { it.dataFolder.start().value() }

    private fun CoreApi.close() = (this as AutoCloseable).close()

    private suspend fun CoreApi.book(): BookView = acervo.load(root).value().books.single()

    @Test
    fun aLooseBookShowsWhatItSaysAboutItselfAndTheFileIsLeftAlone() = runBlocking {
        val file = fictitiousEpub(File(library, "solto.epub"))
        val before = file.readBytes()
        val core = open()
        core.acervo.scan(root).value()
        val book = core.book()
        assertEquals(BookStatus.OK, book.status)
        assertEquals(BOOK_TITLE to BOOK_AUTHOR, book.title to book.author)
        assertEquals("epub", book.format)
        assertNull(book.pages)
        assertNull(book.percent)
        val cover = core.acervo.cover(book.uid).value()
        assertTrue(cover != null && cover[1] == 'P'.code.toByte(), "a PNG of the first page")
        assertContentEquals(before, file.readBytes())
        core.close()
    }

    @Test
    fun thePlaceIsKeptThroughOtherScreensAndReopeningAndTheEndMarksTheBookRead() = runBlocking {
        fictitiousEpub(File(library, "solto.epub"))
        var core = open()
        core.acervo.scan(root).value()
        val uid = core.book().uid
        var reader = core.acervo.reader
        assertTrue(reader.info(root, uid).value().flowing)
        // Nothing was laid out yet, so there is no page the person saw.
        reader.savePosition(root, uid, 3, null, false).value()
        assertNull(core.book().openedAt)

        val first = reader.arrange(root, uid, DESKTOP).value()
        assertEquals(1, first.page)
        val total = first.info.pageCount
        val middle = total / 2
        reader.savePosition(root, uid, middle, null, false).value()
        assertEquals((middle * 100.0 / total).roundToInt(), core.book().percent)

        val onPhone = reader.arrange(root, uid, PHONE, middle).value()
        assertTrue(onPhone.info.pageCount > total)
        assertEquals(middle, reader.arrange(root, uid, DESKTOP, onPhone.page).value().page)

        core.close()
        core = reopen()
        reader = core.acervo.reader
        reader.info(root, uid).value()
        assertEquals(middle, reader.arrange(root, uid, DESKTOP).value().page)
        assertFalse(core.book().read)

        reader.savePosition(root, uid, total, null, false).value()
        assertTrue(core.book().read)
        assertEquals(100, core.book().percent)

        core.acervo.resetProgress(uid).value()
        assertNull(core.book().percent)
        assertFalse(core.book().read)
        reader.info(root, uid).value()
        assertEquals(1, reader.arrange(root, uid, DESKTOP).value().page)
        core.close()
    }

    @Test
    fun aBookWithTwoFormatsOpensAsThePdfUntilAnotherIsAskedFor() = runBlocking {
        writeSyntheticPdf(File(library, "livro.pdf"), 2)
        fictitiousEpub(File(library, "livro.epub"))
        val core = open()
        core.acervo.scan(root).value()
        val uid = core.book().uid
        val reader = core.acervo.reader
        assertFalse(reader.info(root, uid).value().flowing)
        reader.openWith(uid, "epub")
        assertTrue(reader.info(root, uid).value().flowing)
        assertTrue(reader.arrange(root, uid, DESKTOP).value().info.pageCount > 2)
        val lines = reader.layout(root, uid, 1).value().lines
        assertTrue(lines.any { "Paragraph 1 of part 1" in it.text }, "$lines")
        reader.openWith(uid, null)
        assertFalse(reader.info(root, uid).value().flowing)
        core.close()
    }
}
