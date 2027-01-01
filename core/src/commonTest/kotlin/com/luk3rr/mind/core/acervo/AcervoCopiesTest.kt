/*
 * Filename: acervo/AcervoCopiesTest.kt
 * Created on: December 9, 2026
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
import com.luk3rr.mind.core.store.BookStateRow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val AT = "2026-12-09T10:00:00.000Z"
private const val LATER = "2026-12-09T11:00:00.000Z"

private fun <T> Result<T>.ok(): T = assertIs<Result.Ok<T>>(this).data

/** The copies of books across devices, over a folder, a PDF reader and a database that live in memory. */
@Suppress("TooManyFunctions") // one test per behaviour
class AcervoCopiesTest {
    private val memory = MemoryAcervo()
    private val files = FakeBookFiles()
    private val pdfs = FakePdfs()
    private var counter = 0
    private val service = AcervoService(
        AcervoSession(AcervoDatabase(memory, "dir", listOf(ACERVO_MIGRATION)) { 5_000L }, { 5_000L }) { true },
        files,
        pdfs,
        IdSource { "m${++counter}" },
    ) { 5_000L }
    private val copies = service.copies

    private val rows: AcervoRows get() = checkNotNull(memory.rows)

    private fun edit(change: AcervoRows.() -> AcervoRows) {
        memory.rows = (memory.rows ?: AcervoRows(device = "this-device")).change()
    }

    /** A book another device told this one about; its content is [content] and it is on that device. */
    private fun remote(uid: String, content: String, device: String = "pc", title: String = "Remote $uid") = edit {
        val book = BookRow(
            uid,
            "autores/$uid.pdf",
            "pdf",
            title,
            "sha:$content",
            AT,
            deleted = false,
            size = content.length.toLong(),
            pages = 10,
            author = "Someone",
        )
        val format = BookFormatRow(uid, "pdf", content.length.toLong(), "sha:$content", "$uid.pdf")
        copy(books = books + book, formats = formats + format, copies = copies + BookCopyRow(uid, device, "PC", AT))
    }

    private suspend fun views() = service.load(ROOT).ok().books.associateBy { it.uid }

    private suspend fun arrive(uid: String, content: String) {
        pdfs.add("MIND/$uid.pdf")
        files.downloads["sha:$content"] = content
        val found = checkNotNull(files.finishPart(ROOT, "sha:$content", content.length.toLong(), "$uid.pdf"))
        copies.receive(ROOT, uid, found, "sha:$content")
    }

    @Test
    fun aBookOfAnotherDeviceIsNotMissingAndAScanLeavesItAlone() = runTest {
        files.put("mine.pdf", content = "mine")
        pdfs.add("mine.pdf")
        remote("r1", "other")
        service.scan(ROOT) {}.ok()
        val view = views().getValue("r1")
        assertEquals(BookStatus.REMOTE, view.status)
        assertFalse(view.here)
        assertEquals(listOf("PC"), view.elsewhere)
        assertEquals(10 to "Remote r1", view.pages to view.title)
    }

    @Test
    fun aNewFileWithTheContentOfARemoteBookBecomesItsFile() = runTest {
        remote("r1", "same")
        files.put("somewhere/copy.pdf", size = 4, content = "same")
        pdfs.add("somewhere/copy.pdf", title = "Another title")
        val report = service.scan(ROOT) {}.ok()
        assertTrue(report.added.isEmpty())
        val view = views().getValue("r1")
        assertTrue(view.here)
        assertFalse(view.managed)
        assertTrue(rows.copies.any { it.device == "this-device" && !it.deleted })
    }

    @Test
    fun aDownloadedBookKeepsItsNameAndCanLeaveTheDeviceAgain() = runTest {
        remote("r1", "content")
        copies.wish("r1", ROOT).ok()
        assertTrue(views().getValue("r1").wished)
        assertEquals(listOf("r1"), copies.wanted().map { it.uid })
        arrive("r1", "content")
        val here = views().getValue("r1")
        assertTrue(here.here && here.managed && !here.wished && here.coverReady)
        assertEquals("Remote r1" to "Someone", here.title to here.author)
        service.saveState("r1", 7, null, null).ok()
        copies.removeCopy(ROOT, "r1").ok()
        val gone = views().getValue("r1")
        assertFalse(gone.here)
        assertEquals(7, gone.page)
        assertTrue("MIND/r1.pdf" !in files.disk)
        assertTrue(rows.copies.single { it.device == "this-device" }.deleted)
    }

    /** Adds an EPUB of [content] to the book [uid], on the same other device. */
    private fun alsoEpub(uid: String, content: String) = edit {
        val format = BookFormatRow(uid, "epub", content.length.toLong(), "sha:$content", "$uid.epub")
        copy(formats = formats + format, copies = copies + BookCopyRow(uid, "pc", "PC", AT, format = "epub"))
    }

    @Test
    fun eachFormatIsAskedForAndRemovedByItself() = runTest {
        remote("r1", "paper")
        alsoEpub("r1", "flowing")
        copies.wish("r1", ROOT).ok()
        assertEquals(listOf("sha:paper"), copies.wanted().map { it.hash })
        copies.wish("r1", ROOT, "epub").ok()
        assertEquals(listOf("sha:flowing" to "r1.epub"), copies.wanted().map { it.hash to it.name })
        assertEquals("epub", views().getValue("r1").wishedFormat)
        files.downloads["sha:flowing"] = "flowing"
        copies.receive(ROOT, "r1", checkNotNull(files.finishPart(ROOT, "sha:flowing", 7, "r1.epub")), "sha:flowing")
        arrive("r1", "paper")
        val both = views().getValue("r1").copies.associateBy { it.format }
        assertTrue(both.values.all { it.here && it.managed && it.elsewhere == listOf("PC") })
        copies.removeCopy(ROOT, "r1", "epub").ok()
        val left = views().getValue("r1").copies.associateBy { it.format }
        assertTrue(left.getValue("pdf").here)
        assertFalse(left.getValue("epub").here)
        assertTrue("MIND/r1.pdf" in files.disk && "MIND/r1.epub" !in files.disk)
    }

    @Test
    fun theFilesThePersonPutInTheFolderCannotBeRemovedFromTheDevice() = runTest {
        files.put("mine.pdf", content = "mine")
        pdfs.add("mine.pdf")
        service.scan(ROOT) {}.ok()
        val uid = views().keys.single()
        val refused = assertIs<Result.Fail>(copies.removeCopy(ROOT, uid))
        assertEquals(ErrorCode.VALIDATION_ERROR, refused.error.code)
        service.remove(uid).ok()
        assertTrue("mine.pdf" in files.disk)
    }

    @Test
    fun removingFromTheCatalogDeletesOnlyTheCopiesTheAppMadeAndThatDidNotChange() = runTest {
        service.folder = ROOT
        remote("r1", "one")
        remote("r2", "two")
        arrive("r1", "one")
        arrive("r2", "two")
        files.put("MIND/r2.pdf", size = 9, content = "annotated")
        service.remove("r1").ok()
        service.remove("r2").ok()
        assertEquals(listOf("MIND/r2.pdf"), files.disk.keys.toList())
    }

    @Test
    fun addingAPdfMakesABookAndTheSameContentIsNeverKeptTwice() = runTest {
        suspend fun add(name: String, content: String) = copies.add(ROOT, name) {
            val bytes = content.encodeToByteArray()
            it.write(bytes, 0, bytes.size)
        }
        pdfs.add("MIND/notes.pdf", 4, title = "My notes")
        val first = add("notes.pdf", "notes").ok()
        assertFalse(first.known)
        assertEquals("My notes", views().getValue(first.uid).title)
        assertTrue(views().getValue(first.uid).managed)
        val again = add("again.pdf", "notes").ok()
        assertEquals(first.uid to true, again.uid to again.known)
        assertEquals(listOf("MIND/notes.pdf"), files.disk.keys.toList())
        remote("r1", "known")
        pdfs.add("MIND/other.pdf")
        assertEquals("r1", add("other.pdf", "known").ok().uid)
        assertTrue(views().getValue("r1").here)
        assertEquals(ErrorCode.UNSUPPORTED_FILE, assertIs<Result.Fail>(add("book.epub", "x")).error.code)
    }

    @Test
    fun aBookRemovedOnAnotherDeviceTakesItsDownloadedFileAndLeavesThePersonsOne() = runTest {
        remote("r1", "one")
        arrive("r1", "one")
        files.put("mine.pdf", content = "mine")
        pdfs.add("mine.pdf")
        service.scan(ROOT) {}.ok()
        edit { copy(books = books.map { it.copy(deleted = true) }) }
        copies.settle(ROOT)
        assertEquals(listOf("mine.pdf"), files.disk.keys.toList())
        assertTrue(rows.files.isEmpty())
    }

    @Test
    fun oneContentUnderTwoBooksBecomesTheOneWithTheSmallerIdentifierWithTheLaterReading() = runTest {
        files.put("mine.pdf", size = 4, content = "same")
        pdfs.add("mine.pdf")
        service.scan(ROOT) {}.ok()
        service.copies.settle(ROOT)
        val mine = views().keys.single()
        edit {
            copy(
                books = books.map { it.copy(customTitle = "My name") },
                states = listOf(BookStateRow(mine, 5, null, null, LATER)),
            )
        }
        remote("a1", "same")
        edit { copy(states = states + BookStateRow("a1", 2, null, null, AT)) }
        copies.settle(ROOT)
        val view = views().values.single()
        assertEquals("a1", view.uid)
        assertTrue(view.here)
        assertEquals(5 to "My name", view.page to view.title)
        assertEquals(listOf("mine.pdf"), files.disk.keys.toList())
    }

    @Test
    fun theHolderOfTheSmallerIdentifierLeavesTheTwoBooksForTheOtherToUnite() = runTest {
        files.put("mine.pdf", size = 4, content = "same")
        pdfs.add("mine.pdf")
        service.scan(ROOT) {}.ok()
        remote("z9", "same")
        copies.settle(ROOT)
        assertEquals(2, views().size)
    }

    @Test
    fun aCopyOfAnOlderVersionIsAskedAgainAndReplacedWhenTheNewOneArrives() = runTest {
        service.folder = ROOT
        remote("r1", "old")
        arrive("r1", "old")
        edit { copy(formats = formats.map { it.copy(contentHash = "sha:newer", size = 5) }) }
        copies.settle(ROOT)
        assertEquals(listOf("sha:newer"), copies.wanted().map { it.hash })
        assertTrue(views().getValue("r1").here)
        arrive("r1", "newer")
        assertEquals(listOf("MIND/r1 (2).pdf"), files.disk.keys.toList())
        assertTrue(rows.wishes.isEmpty())
    }

    @Test
    fun theFilesOfThisDeviceAreHashedOnceAndServedOnlyWhileUnchanged() = runTest {
        files.put("mine.pdf", content = "mine")
        pdfs.add("mine.pdf", 3)
        service.scan(ROOT) {}.ok()
        val fill = AcervoFill(
            AcervoSession(AcervoDatabase(memory, "dir", listOf(ACERVO_MIGRATION)) { 5_000L }, { 5_000L }) { true },
            files,
            pdfs,
        )
        assertTrue(fill.identify(ROOT))
        assertFalse(fill.identify(ROOT))
        assertEquals(1, files.hashes)
        val book = rows.books.single()
        assertEquals("sha:mine", rows.formats.single().contentHash)
        assertEquals(100L to 3, book.size to book.pages)
        assertEquals("mine.pdf", copies.served(ROOT, "sha:mine")?.relPath)
        assertEquals(book.coverHash?.let { copies.cover(it)?.size }, files.cache.values.single().size)
        files.put("mine.pdf", size = 101, content = "changed")
        assertEquals(null, copies.served(ROOT, "sha:mine"))
    }

    @Test
    fun theOtherDevicesThatHaveABookAreInTheNaturalOrderOfTheirNames() = runTest {
        remote("r1", "other")
        edit {
            copy(copies = listOf("PC 10", "PC 2").map { BookCopyRow("r1", it, it, AT) })
        }
        assertEquals(listOf("PC 2", "PC 10"), views().getValue("r1").elsewhere)
    }
}
