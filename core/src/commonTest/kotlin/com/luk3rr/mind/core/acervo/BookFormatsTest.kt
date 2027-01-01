/*
 * Filename: acervo/BookFormatsTest.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.BookCopyRow
import com.luk3rr.mind.core.store.BookFormatRow
import com.luk3rr.mind.core.store.BookRow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val AT = "2026-12-31T10:00:00.000Z"

private fun <T> Result<T>.ok(): T = assertIs<Result.Ok<T>>(this).data

/** One card for a book with several files: how the scan groups them and follows them. */
@Suppress("TooManyFunctions") // one test per behaviour
class BookFormatsTest {
    private val memory = MemoryAcervo()
    private val files = FakeBookFiles()
    private val pdfs = FakePdfs()
    private var counter = 0
    private val service = AcervoService(
        AcervoSession(AcervoDatabase(memory, "dir", listOf(ACERVO_MIGRATION)) { 5_000L }, { 5_000L }) { true },
        files,
        pdfs,
        IdSource { "b${++counter}" },
    ) { 5_000L }

    private val rows: AcervoRows get() = checkNotNull(memory.rows)

    private fun put(rel: String, content: String = rel, size: Long = 100, modified: Long = 1_000) {
        files.put(rel, size, modified, content)
        if (rel.endsWith(".pdf")) pdfs.add(rel, 10)
    }

    private suspend fun scan() = service.scan(ROOT) {}.ok()

    private suspend fun books() = service.load(ROOT).ok().books.associateBy { it.relPath }

    private suspend fun only() = books().values.single()

    @Test
    fun aCalibreFolderIsOneBookThatOpensTheFirstOfItsFormats() = runTest {
        files.bookFolders += "A/Title (1)"
        put("A/Title (1)/Title.mobi")
        put("A/Title (1)/Title - A.epub")
        put("A/Title (1)/Title.pdf")
        put("A/Title (1)/extra.azw3")
        val report = scan()
        assertEquals(1, report.added.size)
        val book = only()
        assertEquals(listOf("pdf", "epub", "mobi", "azw3"), book.formats)
        assertEquals("pdf" to BookStatus.OK, book.format to book.status)
        assertEquals(10, book.pages)
    }

    @Test
    fun looseFilesAreOneBookOnlyWithTheSameNameInTheSameFolder() = runTest {
        put("a/one.epub")
        put("a/one.mobi")
        put("a/two.mobi")
        put("b/one.epub")
        scan()
        assertEquals(
            listOf(listOf("epub"), listOf("epub", "mobi"), listOf("mobi")),
            books().values.map { it.formats }.sortedBy { it.joinToString() },
        )
    }

    @Test
    fun aSecondFileOfOneFormatIsABookOfItsOwn() = runTest {
        files.bookFolders += "f"
        put("f/a.pdf")
        put("f/b.pdf")
        put("f/a.epub")
        scan()
        assertEquals(2, books().size)
        assertEquals(listOf("pdf", "epub"), books().getValue("f/a.pdf").formats)
    }

    @Test
    fun aBookWithNoFormatTheAppReadsSaysSoAndIsNeverRead() = runTest {
        put("x.mobi")
        put("x.djvu")
        scan()
        val book = only()
        assertEquals(BookStatus.UNSUPPORTED, book.status)
        assertEquals("mobi", book.format)
        assertTrue(book.here)
        assertEquals(0, pdfs.opened)
        assertEquals(ErrorCode.UNSUPPORTED_FILE, assertIs<Result.Fail>(service.open(ROOT, book.uid)).error.code)
    }

    @Test
    fun formatsAddedLaterKeepTheBookAndWhatThePersonDidToIt() = runTest {
        put("a.pdf")
        scan()
        val uid = only().uid
        service.saveState(uid, 4, 1.5, true).ok()
        service.rename(uid, "Mine").ok()
        service.setHidden(uid, true).ok()
        service.setRead(uid, true).ok()
        put("a.epub")
        val report = scan()
        assertEquals(listOf(uid), report.changed)
        assertTrue(report.added.isEmpty())
        val book = only()
        assertEquals(uid to listOf("pdf", "epub"), book.uid to book.formats)
        assertEquals("Mine", book.title)
        assertEquals(4, book.page)
        assertTrue(book.hidden && book.read)
    }

    @Test
    fun aPdfAddedToABookMakesItOpenAsPdf() = runTest {
        put("a.epub")
        scan()
        put("a.pdf")
        scan()
        val book = only()
        assertEquals("pdf" to BookStatus.OK, book.format to book.status)
        assertEquals("pdf", rows.books.single().format)
        assertEquals(10, book.pages)
    }

    @Test
    fun aRemovedFormatLeavesTheCardUnlessAnotherDeviceHasIt() = runTest {
        put("a.pdf")
        put("a.epub")
        put("a.mobi")
        scan()
        val uid = only().uid
        memory.rows = rows.copy(copies = rows.copies + BookCopyRow(uid, "other", "Other", AT, format = "mobi"))
        files.disk.remove("a.epub")
        files.disk.remove("a.mobi")
        scan()
        assertEquals(listOf("pdf", "mobi"), only().formats)
        assertEquals(listOf("pdf"), rows.files.map { it.format })
        assertTrue(rows.formats.single { it.format == "epub" }.deletedAt != null)
        put("a.epub")
        scan()
        assertEquals(listOf("pdf", "epub", "mobi"), only().formats)
        assertNull(rows.formats.single { it.format == "epub" }.deletedAt)
    }

    @Test
    fun aBookWhoseFilesAreAllGoneIsMissingAndComesBack() = runTest {
        put("a.pdf")
        put("a.epub")
        put("other.pdf")
        scan()
        val uid = books().getValue("a.pdf").uid
        files.disk.remove("a.pdf")
        files.disk.remove("a.epub")
        val report = scan()
        assertEquals(listOf(uid), report.missing)
        val gone = books().getValue("a.pdf")
        assertEquals(BookStatus.MISSING to listOf("pdf", "epub"), gone.status to gone.formats)
        put("a.pdf")
        put("a.epub")
        scan()
        assertEquals(BookStatus.OK, books().getValue("a.pdf").status)
    }

    @Test
    fun aMovedBookFolderKeepsItsBook() = runTest {
        files.bookFolders += "old"
        put("old/a.pdf", "pdf-content")
        put("old/a.epub", "epub-content")
        scan()
        val uid = only().uid
        files.disk.clear()
        files.bookFolders.clear()
        files.bookFolders += "new"
        put("new/a.pdf", "pdf-content")
        put("new/a.epub", "epub-content")
        val report = scan()
        assertEquals(listOf(uid), report.moved)
        assertTrue(report.added.isEmpty())
        assertEquals(uid to listOf("pdf", "epub"), only().uid to only().formats)
    }

    @Test
    fun anEditedFlowingFileKeepsWhatThePdfSaysOfTheBook() = runTest {
        put("a.pdf")
        put("a.epub")
        scan()
        put("a.epub", "edited", size = 200, modified = 2_000)
        scan()
        assertEquals(10, rows.books.single().pages)
        assertEquals(200, rows.formats.single { it.format == "epub" }.size)
    }

    @Test
    fun aFileWithTheContentOfAFormatOfAnotherDeviceJoinsThatBook() = runTest {
        val book = BookRow("r1", "somewhere/a.epub", "epub", "Remote", null, AT, deleted = false)
        val format = BookFormatRow("r1", "epub", 4, "sha:same", "a.epub")
        memory.rows = AcervoRows(books = listOf(book), formats = listOf(format), device = "this-device")
        put("here/renamed.epub", "same", size = 4)
        val report = scan()
        assertTrue(report.added.isEmpty())
        val view = only()
        assertEquals("r1" to true, view.uid to view.here)
        assertFalse(view.managed)
    }
}
