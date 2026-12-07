/*
 * Filename: acervo/BookReaderTest.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.reader.PdfReading
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private fun <T> Result<T>.ok(): T = assertIs<Result.Ok<T>>(this).data

/** The reader of a book of the catalog, over a folder and a PDF reader that live in memory. */
class BookReaderTest {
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
    private val reader = BookReader(service, pdfs, PdfReading(pdfs, TextNormalizer.None))

    private suspend fun uid(): String {
        files.put("a.pdf")
        pdfs.add("a.pdf", 6, "T")
        service.scan(ROOT) {}.ok()
        return service.load(ROOT).ok().books.single().uid
    }

    @Test
    fun aBookOpensWhereAndHowThePersonLeftIt() = runTest {
        val uid = uid()
        service.saveState(uid, 4, 1.5, true).ok()
        val info = reader.info(ROOT, uid).ok()
        assertEquals(6, info.info.pageCount)
        assertEquals(4, info.info.lastPage)
        assertEquals(1.5 to true, info.zoom to info.continuous)
        assertEquals("T", info.info.title)
    }

    @Test
    fun aSavedPageBeyondTheEndOfAnEditedBookIsDropped() = runTest {
        val uid = uid()
        service.saveState(uid, 6, null, null).ok()
        pdfs.add("a.pdf", 3, "T")
        files.put("a.pdf", size = 200, modifiedMs = 2_000)
        assertEquals(null, reader.info(ROOT, uid).ok().info.lastPage)
    }

    @Test
    fun anEditedFileIsDrawnAgainInsteadOfFromTheCache() = runTest {
        val uid = uid()
        val before = reader.page(ROOT, uid, 1, 1.0).ok()
        assertEquals(before, reader.page(ROOT, uid, 1, 1.0).ok(), "the same state of the file is cached")
        files.put("a.pdf", size = 300, modifiedMs = 3_000)
        assertNotEquals(true, reader.page(ROOT, uid, 1, 1.0).ok() === before)
    }

    @Test
    fun aPageThatDoesNotExistAndAMissingFileAreRefused() = runTest {
        val uid = uid()
        assertEquals(ErrorCode.VALIDATION_ERROR, assertIs<Result.Fail>(reader.page(ROOT, uid, 99, 1.0)).error.code)
        files.disk.clear()
        assertEquals(ErrorCode.FILE_MISSING, assertIs<Result.Fail>(reader.info(ROOT, uid)).error.code)
    }

    @Test
    fun theFileIsLetGoWhenTheReaderCloses() = runTest {
        val uid = uid()
        val before = pdfs.released
        reader.release(ROOT, uid).ok()
        assertTrue(pdfs.released > before)
    }
}
