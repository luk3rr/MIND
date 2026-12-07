/*
 * Filename: acervo/AcervoServiceTest.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun <T> Result<T>.ok(): T = assertIs<Result.Ok<T>>(this).data

/** The catalog over a folder, a PDF reader and a database that live in memory. */
@Suppress("TooManyFunctions") // one test per behaviour
class AcervoServiceTest {
    private val memory = MemoryAcervo()
    private val files = FakeBookFiles()
    private val pdfs = FakePdfs()
    private var writable = true
    private var counter = 0
    private val ids = IdSource { "b${++counter}" }
    private val service = AcervoService(
        AcervoSession(AcervoDatabase(memory, "dir", listOf(ACERVO_MIGRATION)) { 5_000L }, { 5_000L }) { writable },
        files,
        pdfs,
        ids,
    ) { 5_000L }

    private fun book(
        rel: String,
        pageCount: Int = 10,
        title: String? = null,
        size: Long = 100,
        modified: Long = 1_000,
    ) {
        files.put(rel, size, modified)
        pdfs.add(rel, pageCount, title)
    }

    private suspend fun catalog() = service.load(ROOT).ok().books

    private suspend fun scan() = service.scan(ROOT) {}.ok()

    @Test
    fun theFirstScanMakesABookOfEachPdfAndCountsTheOtherFormats() = runTest {
        book("a/one.pdf", 12)
        book("two.PDF.pdf", 5, "A Title")
        files.others["epub"] = 2
        val report = scan()
        assertEquals(2, report.added.size)
        assertEquals(mapOf("epub" to 2), report.otherFormats)
        val books = catalog().associateBy { it.relPath }
        assertEquals("one", books.getValue("a/one.pdf").title)
        assertEquals(TitleSource.FILE, books.getValue("a/one.pdf").titleSource)
        assertEquals("A Title", books.getValue("two.PDF.pdf").title)
        assertEquals(12, books.getValue("a/one.pdf").pages)
        assertTrue(books.values.all { it.status == BookStatus.OK && it.coverReady })
        assertEquals(2, files.cache.size)
    }

    @Test
    fun theNameAndTheCoverComeFromCalibreFirstWhenItsFilesAreThere() = runTest {
        book("x/book.pdf", 3, "From the PDF")
        files.titles["x/book.pdf"] = "From Calibre"
        files.covers["x/book.pdf"] = byteArrayOf(1, 2, 3)
        scan()
        val view = catalog().single()
        assertEquals("From Calibre" to TitleSource.CALIBRE, view.title to view.titleSource)
        assertTrue(files.cache.keys.single().endsWith(".jpg"))
        assertEquals(listOf<Byte>(1, 2, 3), service.cover(view.uid).ok()?.toList())
    }

    @Test
    fun aBlankTitleDoesNotCount() {
        assertEquals("file" to TitleSource.FILE, titleOf("  ", "", "dir/file.pdf"))
        assertEquals("pdf" to TitleSource.PDF, titleOf(null, " pdf ", "dir/file.pdf"))
        assertEquals("opf" to TitleSource.CALIBRE, titleOf("opf", "pdf", "dir/file.pdf"))
    }

    @Test
    fun scanningAgainReadsNothingFromTheBooks() = runTest {
        book("a.pdf")
        book("b.pdf")
        scan()
        val opened = pdfs.opened
        val hashes = files.hashes
        val report = scan()
        assertTrue(report.added.isEmpty() && report.changed.isEmpty() && report.moved.isEmpty())
        assertEquals(opened, pdfs.opened)
        assertEquals(hashes, files.hashes)
    }

    @Test
    fun anEditedPdfKeepsItsIdentityAndProgressAndIsReadAgain() = runTest {
        book("a.pdf", 10, "Old")
        scan()
        val uid = catalog().single().uid
        service.saveState(uid, 7, 1.5, true).ok()
        val before = files.cache.keys.single()
        files.put("a.pdf", size = 150, modifiedMs = 2_000)
        pdfs.add("a.pdf", 14, "New")
        val report = scan()
        assertEquals(listOf(uid), report.changed)
        val view = catalog().single()
        assertEquals(uid, view.uid)
        assertEquals("New", view.title)
        assertEquals(14, view.pages)
        assertEquals(7, view.page)
        assertEquals(setOf(uid), catalog().map { it.uid }.toSet())
        assertFalse(before in files.cache)
        assertEquals(1, files.cache.size)
        val opened = service.open(ROOT, uid).ok()
        assertEquals(7, opened.page)
        assertEquals(1.5, opened.zoom)
        assertEquals(true, opened.continuous)
    }

    @Test
    fun aBookThatIsOpenedGetsItsHashThenAndNotBefore() = runTest {
        book("a.pdf")
        scan()
        assertEquals(0, files.hashes)
        val uid = catalog().single().uid
        service.open(ROOT, uid).ok()
        assertEquals(1, files.hashes)
        service.open(ROOT, uid).ok()
        assertEquals(1, files.hashes)
        assertEquals("sha:a.pdf", service.details(uid).ok().contentHash)
    }

    @Test
    fun aBookEditedAfterTheScanIsTakenAsEditedWhenItIsOpened() = runTest {
        book("a.pdf")
        scan()
        val uid = catalog().single().uid
        service.open(ROOT, uid).ok()
        files.put("a.pdf", size = 999, modifiedMs = 9_000, content = "new content")
        service.open(ROOT, uid).ok()
        assertEquals(2, files.hashes)
        assertEquals("sha:new content", service.details(uid).ok().contentHash)
        assertEquals(BookStatus.NEW, catalog().single().status)
    }

    @Test
    fun aMovedOrRenamedFileKeepsTheBookWhenItsHashIsTheSame() = runTest {
        book("old/a.pdf")
        book("other.pdf", size = 100)
        scan()
        val ids = catalog().associate { it.relPath to it.uid }
        service.open(ROOT, ids.getValue("old/a.pdf")).ok()
        service.open(ROOT, ids.getValue("other.pdf")).ok()
        files.disk.remove("old/a.pdf")
        files.disk["new/b.pdf"] = Disk(100, 1_000, "old/a.pdf")
        pdfs.add("new/b.pdf")
        val before = files.hashes
        val report = scan()
        assertEquals(listOf(ids.getValue("old/a.pdf")), report.moved)
        assertTrue(report.added.isEmpty() && report.missing.isEmpty())
        assertEquals(before + 1, files.hashes, "only the candidate was read")
        assertEquals("new/b.pdf", catalog().first { it.uid == ids.getValue("old/a.pdf") }.relPath)
    }

    @Test
    fun aDifferentFileOfTheSameSizeIsNotTakenForAMove() = runTest {
        book("a.pdf")
        scan()
        val uid = catalog().single().uid
        service.open(ROOT, uid).ok()
        files.disk.remove("a.pdf")
        files.disk["b.pdf"] = Disk(100, 1_000, "something else")
        pdfs.add("b.pdf")
        val report = scan()
        assertTrue(report.moved.isEmpty())
        assertEquals(listOf(uid), report.missing)
        assertEquals(1, report.added.size)
    }

    @Test
    fun withoutAHashSizeAndDateTellAMove() = runTest {
        book("a.pdf")
        scan()
        val uid = catalog().single().uid
        files.disk["z/a.pdf"] = files.disk.remove("a.pdf")!!
        pdfs.add("z/a.pdf")
        assertEquals(listOf(uid), scan().moved)
        assertEquals(0, files.hashes)
    }

    @Test
    fun aFileThatIsGoneIsMissingKeepingTheProgressAndComesBack() = runTest {
        book("a.pdf")
        book("stays.pdf")
        scan()
        val uid = catalog().first { it.relPath == "a.pdf" }.uid
        service.saveState(uid, 4, null, null).ok()
        val saved = files.disk.remove("a.pdf")!!
        assertEquals(listOf(uid), scan().missing)
        assertEquals(BookStatus.MISSING, catalog().first { it.uid == uid }.status)
        assertEquals(4, catalog().first { it.uid == uid }.page)
        assertTrue(scan().missing.isEmpty(), "already missing")
        files.disk["a.pdf"] = saved
        scan()
        val back = catalog().first { it.uid == uid }
        assertEquals(uid to BookStatus.OK, back.uid to back.status)
        assertEquals(4, back.page)
    }

    @Test
    fun aFolderThatCannotBeReachedChangesNothing() = runTest {
        book("a.pdf")
        scan()
        files.reachable = false
        val failure = assertIs<Result.Fail>(service.scan(ROOT) {})
        assertEquals(ErrorCode.FILE_MISSING, failure.error.code)
        assertFalse(service.load(ROOT).ok().folderAvailable)
        assertEquals(BookStatus.OK, catalog().single().status)
    }

    @Test
    fun anEmptyFolderThatHadBooksIsTakenForADiskThatIsNotMounted() = runTest {
        book("a.pdf")
        scan()
        files.disk.clear()
        val report = scan()
        assertTrue(report.folderUnavailable)
        assertEquals(BookStatus.OK, catalog().single().status)
    }

    @Test
    fun lockedAndBrokenPdfsAreLabelledAndTheScanGoesOn() = runTest {
        book("ok.pdf")
        book("locked.pdf")
        book("broken.pdf")
        pdfs.locked += "$ROOT/locked.pdf"
        pdfs.broken += "$ROOT/broken.pdf"
        scan()
        val status = catalog().associate { it.relPath to it.status }
        assertEquals(BookStatus.OK, status["ok.pdf"])
        assertEquals(BookStatus.LOCKED, status["locked.pdf"])
        assertEquals(BookStatus.BROKEN, status["broken.pdf"])
        assertEquals("locked", catalog().first { it.relPath == "locked.pdf" }.title)
    }

    @Test
    fun removingABookForgetsItAndNeverTouchesTheFile() = runTest {
        book("a.pdf")
        scan()
        val uid = catalog().single().uid
        service.saveState(uid, 4, null, null).ok()
        service.remove(uid).ok()
        assertTrue(catalog().isEmpty())
        assertTrue(files.cache.isEmpty())
        assertTrue("a.pdf" in files.disk)
        scan()
        val again = catalog().single()
        assertNotEquals(uid, again.uid)
        assertNull(again.page)
    }

    @Test
    fun resettingTheProgressTakesTheBookBackToTheStart() = runTest {
        book("a.pdf")
        scan()
        val uid = catalog().single().uid
        service.saveState(uid, 9, 2.0, false).ok()
        service.resetProgress(uid).ok()
        assertNull(catalog().single().page)
        val opened = service.open(ROOT, uid).ok()
        assertEquals(1 to null, opened.page to opened.zoom)
    }

    @Test
    fun nothingIsWrittenWhenTheFolderMayNotBeWritten() = runTest {
        book("a.pdf")
        writable = false
        assertIs<Result.Fail>(service.scan(ROOT) {})
        assertNull(memory.rows)
        assertTrue(service.load(ROOT).ok().books.isEmpty())
    }

    @Test
    fun cancellingTheScanLeavesTheBooksToBeReadNextTime() = runTest {
        repeat(4) { book("b$it.pdf") }
        var job: Job? = null
        job = launch {
            service.scan(ROOT) { progress ->
                if (progress.phase == ScanPhase.READING &&
                    progress.done == 1
                ) {
                    job?.cancel(CancellationException("stop"))
                }
            }
        }
        job.join()
        val states = catalog().map { it.status }
        assertEquals(4, states.size)
        assertTrue(states.any { it == BookStatus.NEW }, "some were left for later")
        assertTrue(states.any { it == BookStatus.OK }, "what was done is kept")
        scan()
        assertTrue(catalog().all { it.status == BookStatus.OK && it.coverReady })
    }

    @Test
    fun aCoverThatWasDeletedIsMadeAgain() = runTest {
        book("a.pdf")
        scan()
        files.cache.clear()
        scan()
        assertTrue(catalog().single().coverReady)
        assertEquals(1, files.cache.size)
    }

    @Test
    fun aLargeCatalogIsScannedAgainWithoutReadingAnyBook() = runTest {
        repeat(5_000) { files.put("shelf/${it / 100}/book$it.pdf", size = 10L + it, modifiedMs = 1_000L + it) }
        val first = service.scan(ROOT) {}.ok()
        assertEquals(5_000, first.added.size)
        val opened = pdfs.opened
        val hashes = files.hashes
        val again = scan()
        assertTrue(again.added.isEmpty() && again.changed.isEmpty() && again.missing.isEmpty())
        assertEquals(opened, pdfs.opened)
        assertEquals(hashes, files.hashes)
        assertEquals(5_000, again.books)
    }
}
