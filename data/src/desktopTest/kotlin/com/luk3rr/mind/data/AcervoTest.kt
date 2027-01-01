/*
 * Filename: AcervoTest.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.acervo.BookStatus
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.reader.PdfDocuments
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val START = 1_773_154_800_000L

private fun <T> Result<T>.data(): T {
    if (this is Result.Fail) throw AssertionError(error.toString())
    return (this as Result.Ok<T>).data
}

/** What a folder holds, to prove a scan changed nothing in it. */
private fun snapshot(root: File): Map<String, Triple<Long, Long, Int>> = root.walkTopDown().filter { it.isFile }
    .associate { it.relativeTo(root).path to Triple(it.length(), it.lastModified(), it.readBytes().contentHashCode()) }

/** The catalog over a real folder of PDFs and a real `acervo.db`, in folders that are removed after each test. */
@Suppress("TooManyFunctions") // one test per behaviour
class AcervoTest {
    private val data = scratchFolder("mind-acervo-data")
    private val library = scratchFolder("mind-acervo-library")
    private val root = library.absolutePath

    @AfterTest
    fun remove() {
        data.deleteRecursively()
        library.deleteRecursively()
    }

    private fun core(): CoreApi = MindCore.open(data.absolutePath, { START }, { 0 })

    private suspend fun claimed(): CoreApi = core().also { it.dataFolder.start().data() }

    private fun CoreApi.close() = (this as AutoCloseable).close()

    private suspend fun CoreApi.books(): List<BookView> = acervo.load(root).data().books

    private fun pdf(rel: String, pages: Int = 2, title: String? = null, author: String? = null): File =
        File(library, rel).also {
            it.parentFile.mkdirs()
            writeSyntheticPdf(it, pages, title = title, author = author)
        }

    @Test
    fun aRealFolderIsScannedAndNotChangedByIt() = runBlocking {
        pdf("Autor/Um Livro/um.pdf", 3, title = "Um Título")
        pdf("solto.pdf", author = "Autor do PDF")
        pdf(".oculta/escondido.pdf")
        File(
            library,
            "Autor/Um Livro/metadata.opf",
        ).writeText(
            "<package><dc:title>Do Calibre &amp; Cia</dc:title>" +
                "<dc:creator opf:role=\"aut\">Ana Lima</dc:creator><dc:creator>Bruno Reis</dc:creator></package>",
        )
        File(library, "livro.epub").writeText("x")
        File(library, "solto.pdf").setLastModified(START - 86_400_000)
        File(library, "corrompido.pdf").writeText("not a pdf")
        val before = snapshot(library)
        val core = claimed()
        val report = core.acervo.scan(root).data()
        val books = core.books().associateBy { it.relPath }
        assertEquals(setOf("Autor/Um Livro/um.pdf", "solto.pdf", "corrompido.pdf", "livro.epub"), books.keys)
        assertEquals("Do Calibre & Cia", books.getValue("Autor/Um Livro/um.pdf").title)
        assertEquals(3, books.getValue("Autor/Um Livro/um.pdf").pages)
        assertEquals("solto", books.getValue("solto.pdf").title)
        assertEquals("Ana Lima, Bruno Reis", books.getValue("Autor/Um Livro/um.pdf").author)
        assertEquals("Autor do PDF", books.getValue("solto.pdf").author)
        assertEquals(BookStatus.BROKEN, books.getValue("corrompido.pdf").status)
        assertEquals(4, report.added.size)
        assertEquals(BookStatus.UNSUPPORTED, books.getValue("livro.epub").status)
        assertTrue(books.values.filter { it.status == BookStatus.OK }.all { it.coverReady })
        val cover = core.acervo.cover(books.getValue("solto.pdf").uid).data()
        assertTrue(cover != null && cover.size > 8 && cover[1] == 'P'.code.toByte(), "a PNG of the first page")
        core.close()
        assertEquals(before, snapshot(library), "the folder of the books is only read")
    }

    @Test
    fun aSymbolicLinkToAFolderIsNotFollowed() = runBlocking {
        val outside = scratchFolder("mind-acervo-outside")
        File(outside, "fora.pdf").also { writeSyntheticPdf(it) }
        pdf("dentro.pdf")
        Files.createSymbolicLink(File(library, "atalho").toPath(), outside.toPath())
        val core = claimed()
        core.acervo.scan(root).data()
        assertEquals(listOf("dentro.pdf"), core.books().map { it.relPath })
        core.close()
        outside.deleteRecursively()
        Unit
    }

    private fun PdfDocuments.outlineOf(path: String) = runBlocking { outline(path) }

    @Test
    fun editingAPdfByAddingABookmarkIsSeenWithoutLosingTheProgress() = runBlocking {
        val file = pdf("livro.pdf", 3, title = "Antes")
        pdf("outro.pdf")
        val core = claimed()
        core.acervo.scan(root).data()
        val book = core.books().first { it.relPath == "livro.pdf" }
        core.acervo.open(root, book.uid).data()
        core.acervo.saveState(book.uid, 2, 1.25, true).data()
        val documents = PdfBoxDocuments()
        assertTrue(documents.outlineOf(file.path).isEmpty())
        val untouched = core.books().first { it.relPath == "outro.pdf" }

        Loader.loadPDF(file).use { document ->
            document.documentInformation.title = "Depois"
            document.documentCatalog.documentOutline = PDDocumentOutline().apply {
                addLast(
                    PDOutlineItem().apply {
                        title = "Capítulo 1"
                        setDestination(document.getPage(1))
                    },
                )
            }
            document.save(file)
        }
        file.setLastModified(START)
        val report = core.acervo.scan(root).data()
        assertEquals(listOf(book.uid), report.changed)
        val after = core.books().first { it.relPath == "livro.pdf" }
        assertEquals(book.uid, after.uid)
        assertEquals("Depois", after.title)
        assertEquals(2, after.page)
        assertEquals(untouched, core.books().first { it.relPath == "outro.pdf" }, "the other book was not read again")
        assertEquals(listOf("Capítulo 1"), documents.outlineOf(file.path).map { it.title })
        val opened = core.acervo.open(root, book.uid).data()
        assertEquals(Triple(2, 1.25, true), Triple(opened.page, opened.zoom, opened.continuous))
        documents.close()
        core.close()
    }

    @Test
    fun aMovedFileKeepsItsBookByItsContent() = runBlocking {
        val file = pdf("a/livro.pdf", 4)
        pdf("b.pdf", 2)
        val core = claimed()
        core.acervo.scan(root).data()
        val book = core.books().first { it.relPath == "a/livro.pdf" }
        core.acervo.open(root, book.uid).data()
        core.acervo.saveState(book.uid, 3, null, null).data()
        File(library, "novo").mkdirs()
        assertTrue(file.renameTo(File(library, "novo/renomeado.pdf")))
        val report = core.acervo.scan(root).data()
        assertEquals(listOf(book.uid), report.moved)
        val moved = core.books().first { it.uid == book.uid }
        assertEquals("novo/renomeado.pdf" to 3, moved.relPath to moved.page)
        assertEquals(BookStatus.OK, moved.status)
        core.close()
    }

    @Test
    fun theCatalogSurvivesReopeningTheApp() = runBlocking {
        pdf("a.pdf")
        val first = claimed()
        first.acervo.scan(root).data()
        val uid = first.books().single().uid
        first.acervo.saveState(uid, 2, null, null).data()
        first.close()
        val second = core()
        val book = second.books().single()
        assertEquals(uid to 2, book.uid to book.page)
        assertFalse(File(data, "acervo.db.new").exists())
        second.close()
    }
}
