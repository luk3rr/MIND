/*
 * Filename: BookEditsTest.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.BookRow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun <T> Result<T>.ok(): T = assertIs<Result.Ok<T>>(this).data

/** What the person changes about a book (its name, whether it is hidden) and who wrote it. */
class BookEditsTest {
    private val memory = MemoryAcervo()
    private val files = FakeBookFiles()
    private val pdfs = FakePdfs()
    private var writable = true
    private var counter = 0
    private val service = AcervoService(
        AcervoSession(AcervoDatabase(memory, "dir", listOf(ACERVO_MIGRATION)) { 5_000L }, { 5_000L }) { writable },
        files,
        pdfs,
        IdSource { "b${++counter}" },
    ) { 5_000L }

    private fun book(rel: String, title: String? = null, size: Long = 100, modified: Long = 1_000) {
        files.put(rel, size, modified)
        pdfs.add(rel, 10, title)
    }

    private suspend fun catalog() = service.load(ROOT).ok().books

    private suspend fun scan() = service.scan(ROOT) {}.ok()

    @Test
    fun aNameGivenByThePersonOutlivesScansMovesAndEditsUntilItIsTakenBack() = runTest {
        book("a.pdf", "Do PDF")
        scan()
        val uid = catalog().single().uid
        service.rename(uid, "  Meu nome  ").ok()
        assertEquals("Meu nome" to TitleSource.CUSTOM, catalog().single().let { it.title to it.titleSource })
        assertTrue(catalog().single().renamed)

        files.put("a.pdf", size = 150, modifiedMs = 2_000)
        pdfs.add("a.pdf", 12, "Editado")
        scan()
        files.disk["b/a.pdf"] = checkNotNull(files.disk.remove("a.pdf"))
        pdfs.add("b/a.pdf", 12, "Editado")
        scan()
        val moved = catalog().single()
        assertEquals("b/a.pdf" to "Meu nome", moved.relPath to moved.title)
        assertEquals("Meu nome", service.open(ROOT, uid).ok().title)

        service.rename(uid, null).ok()
        val back = catalog().single()
        assertEquals("Editado", back.title)
        assertFalse(back.renamed)
    }

    @Test
    fun anEmptyNameAndABookThatIsNotThereAreRefused() = runTest {
        book("a.pdf")
        scan()
        val uid = catalog().single().uid
        val empty = assertIs<Result.Fail>(service.rename(uid, "   "))
        assertEquals(ErrorCode.VALIDATION_ERROR, empty.error.code)
        assertIs<Result.Fail>(service.rename("nobody", "x"))
        assertIs<Result.Fail>(service.setHidden("nobody", true))
        assertEquals("a", catalog().single().title)
    }

    @Test
    fun aHiddenBookStaysInTheCatalogMarkedAndComesBack() = runTest {
        book("a.pdf")
        book("b.pdf")
        scan()
        val uid = catalog().first { it.relPath == "a.pdf" }.uid
        service.setHidden(uid, true).ok()
        assertEquals(listOf(true, false), catalog().sortedBy { it.relPath }.map { it.hidden })
        scan()
        assertTrue(catalog().first { it.uid == uid }.hidden)
        service.setHidden(uid, false).ok()
        assertFalse(catalog().first { it.uid == uid }.hidden)
    }

    @Test
    fun inReadOnlyNothingIsRenamedOrHidden() = runTest {
        book("a.pdf")
        scan()
        val uid = catalog().single().uid
        writable = false
        assertIs<Result.Fail>(service.rename(uid, "Outro"))
        assertIs<Result.Fail>(service.setHidden(uid, true))
    }

    @Test
    fun theAuthorComesFromCalibreFirstThenFromThePdf() = runTest {
        book("calibre/a.pdf")
        book("pdf/b.pdf")
        book("none/c.pdf")
        files.authors["calibre/a.pdf"] = "Autora Calibre"
        pdfs.authors["$ROOT/calibre/a.pdf"] = "Autor do PDF"
        pdfs.authors["$ROOT/pdf/b.pdf"] = " Autor do PDF "
        scan()
        assertEquals(
            listOf("Autora Calibre", "", "Autor do PDF"),
            catalog().sortedBy { it.relPath }.map { it.author },
        )
        assertEquals("", authorOf("  ", null))
    }

    @Test
    fun booksReadBeforeTheAuthorWasKeptGetItOnTheNextScanWithoutDrawingTheirCoverAgain() = runTest {
        book("a.pdf")
        scan()
        // The book as the first version of the catalog left it: read, with its cover, and no author.
        memory.rows = checkNotNull(memory.rows).let { rows ->
            rows.copy(books = rows.books.map { it.copy(author = null) })
        }
        pdfs.authors["$ROOT/a.pdf"] = "Fulano"
        val opened = pdfs.opened
        val covers = files.cache.toMap()
        scan()
        assertEquals("Fulano", catalog().single().author)
        assertEquals(opened, pdfs.opened, "the pages and the cover are not read again")
        assertEquals(covers.keys, files.cache.keys)
        val again = pdfs.released
        scan()
        assertEquals(again, pdfs.released, "a book whose author was looked for is not read for it again")
    }

    @Test
    fun aRowOfTheFirstVersionShowsTheNameOfItsFiles() {
        val row = BookRow("b1", "a.pdf", "pdf", "Do arquivo", null, "t", deleted = false)
        assertEquals(null to false, row.customTitle to row.hidden)
    }

    @Test
    fun reachingTheEndMarksABookAsReadUntilThePersonUnmarksIt() = runTest {
        book("a.pdf")
        scan()
        val uid = catalog().single().uid
        suspend fun at(page: Int) = service.saveState(uid, page, null, null).ok()
        suspend fun read() = catalog().single().read

        at(9)
        assertFalse(read())
        at(10)
        assertTrue(read())
        at(3)
        assertTrue(read())

        service.setRead(uid, false).ok()
        assertFalse(read())
        assertEquals(3, catalog().single().page)
        at(10)
        assertTrue(read())
        service.setRead(uid, false).ok()
        at(10)
        assertFalse(read())

        service.setRead(uid, true).ok()
        service.resetProgress(uid).ok()
        assertFalse(read())
        assertIs<Result.Fail>(service.setRead("nobody", true))
    }
}
