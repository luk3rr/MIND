/*
 * Filename: AcervoSyncTest.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.sync.FileStage
import com.luk3rr.mind.core.sync.bookKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val BOOK_WAIT_MS = 30_000L

private fun <T> Result<T>.value(): T = (this as? Result.Ok)?.data ?: error(toString())

/** A computer and a tablet exchanging the catalog of books and their files, over real databases, files and TLS. */
@Suppress("TooManyFunctions") // the two devices and what is read of them
class AcervoSyncTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val folders = mutableListOf<File>()
    private val devices = mutableListOf<Device>()

    @AfterTest
    fun remove() {
        devices.forEach { it.stop() }
        scope.cancel()
        folders.forEach { it.deleteRecursively() }
    }

    private fun folder(name: String) = scratchFolder("mind-books-$name-").also { folders += it }

    /** A data folder started from nothing, as the app leaves it on a new device. */
    private fun claimed(name: String) = folder(name).also { dir ->
        val core = DefaultCoreApi(BundledStoreFactory { DEVICE_NOW }, dir.path, DEVICE_KNOWN) { DEVICE_NOW }
        runBlocking { core.dataFolder.start().value() }
        core.close()
    }

    /** The computer, where the person chooses the folder of the books. */
    private fun computer(dir: File, books: File): Device = Device(dir, "pc", scope, FolderBookFiles(dir.path)).also {
        devices += it
        it.core.acervo.useFolder(books.path)
    }

    /** The tablet, whose books live inside its data folder. */
    private fun tablet(dir: File): Device = Device(
        dir,
        "tablet",
        scope,
        FolderBookFiles(dir.path, fixedRoot = "${dir.path}/books", receivedFolder = ""),
    ).also { devices += it }

    private suspend fun eventually(what: String, check: suspend () -> Boolean) {
        val until = System.currentTimeMillis() + BOOK_WAIT_MS
        while (!runCatching { check() }.getOrDefault(false)) {
            check(System.currentTimeMillis() < until) { "gave up waiting for: $what" }
            delay(100)
        }
    }

    private suspend fun Device.books(): List<BookView> = core.acervo.load(null).value().books

    private suspend fun Device.book(): BookView = books().single()

    private fun File.pdfs() = walk().filter { it.isFile && it.extension == "pdf" }.toList()

    private fun File.sha() = MessageDigest.getInstance("SHA-256").digest(readBytes())
        .joinToString("") { "%02x".format(it) }

    @Test
    fun aBookOfTheComputerIsAskedForOnTheTabletArrivesAndLeavesAgain() = runBlocking<Unit> {
        val books = folder("library")
        val original = File(books, "Synthetic Book.pdf").also { writeSyntheticPdf(it, pages = 40) }
        val pc = computer(claimed("pc"), books)
        val tabletData = claimed("tablet")
        val tablet = tablet(tabletData)
        val tabletBooks = File(tabletData, "books")
        pc.core.acervo.scan(books.path).value()
        pc.engine.setEnabled(true)
        tablet.engine.setEnabled(true)
        tablet.engine.pair(pc.engine.offerPairing().qrText)
        val pull = suspend { tablet.engine.syncNow(pc.identity.deviceId) }

        eventually("the catalog with its cover on the tablet") {
            pull()
            tablet.book().let { !it.here && it.coverReady && it.elsewhere == listOf("pc") && it.pages == 40 }
        }
        val uid = tablet.book().uid
        assertTrue(tabletBooks.pdfs().isEmpty(), "nothing comes without being asked for")

        // Half of the file is here from a download that was cut: it goes on from there.
        val bytes = original.readBytes()
        File(tabletBooks, ".incoming/${original.sha()}.part").also { it.parentFile.mkdirs() }
            .writeBytes(bytes.copyOf(bytes.size / 2))
        tablet.core.acervo.ask(uid).value()
        eventually("the book on the tablet") { tablet.book().here }
        assertContentEquals(bytes, tabletBooks.pdfs().single().readBytes())
        assertTrue(tablet.book().managed)
        assertFalse(tablet.book().wished)
        eventually("the computer to know the tablet has it") {
            pc.engine.syncNow(tablet.identity.deviceId)
            pc.book().elsewhere == listOf("tablet")
        }

        // Removing the copy of the tablet keeps the book and the file of the computer.
        tablet.core.acervo.removeCopy(uid).value()
        assertTrue(tabletBooks.pdfs().isEmpty())
        assertFalse(tablet.book().here)
        assertContentEquals(bytes, original.readBytes())

        // Asked for while the computer is off, it waits and arrives when the computer is back.
        pc.engine.setEnabled(false)
        tablet.core.acervo.ask(uid).value()
        eventually("the request waiting") {
            tablet.engine.files.value.files.any { it.key == bookKey(uid) && it.stage == FileStage.WAITING }
        }
        pc.engine.setEnabled(true)
        tablet.engine.setAddress(pc.identity.deviceId, "127.0.0.1", checkNotNull(pc.engine.status.value.port))
        eventually("the book after the computer came back") {
            pull()
            tablet.book().here
        }
    }

    @Test
    fun aBookWithSeveralFormatsIsOneCardOnBothDevicesAndTheTabletFetchesTheOneThatOpens() = runBlocking<Unit> {
        val books = folder("library")
        val calibre = File(books, "Author/Title (1)").apply { mkdirs() }
        File(calibre, "metadata.opf").writeText("<package><dc:title>Fictitious Title</dc:title></package>")
        val pdf = File(calibre, "Title.pdf").also { writeSyntheticPdf(it, pages = 4) }
        File(calibre, "Title.epub").writeText("fictitious epub")
        File(books, "Only Epub.epub").writeText("another fictitious epub")
        val pc = computer(claimed("pc"), books)
        val tabletData = claimed("tablet")
        val tablet = tablet(tabletData)
        pc.core.acervo.scan(books.path).value()
        assertEquals(2, pc.books().size)
        pc.engine.setEnabled(true)
        tablet.engine.setEnabled(true)
        tablet.engine.pair(pc.engine.offerPairing().qrText)
        eventually("both books with their formats on the tablet") {
            tablet.engine.syncNow(pc.identity.deviceId)
            tablet.books().map { it.formats }.sortedBy { it.size } ==
                listOf(listOf("epub"), listOf("pdf", "epub"))
        }
        val both = tablet.books().single { it.formats.size == 2 }
        assertEquals("Fictitious Title" to "pdf", both.title to both.format)
        tablet.core.acervo.ask(both.uid).value()
        eventually("the book on the tablet") {
            tablet.engine.syncNow(pc.identity.deviceId)
            tablet.books().single { it.uid == both.uid }.here
        }
        val received = File(tabletData, "books").walk().filter { it.isFile && !it.name.endsWith(".part") }.toList()
        assertEquals(listOf("pdf"), received.map { it.extension })
        assertContentEquals(pdf.readBytes(), received.single().readBytes())
    }

    @Test
    fun aBookAddedOnTheTabletGoesToTheComputerAndRemovingItFromTheCatalogSparesThePersonsFiles() = runBlocking<Unit> {
        val books = folder("library")
        val own = File(books, "Own Book.pdf").also { writeSyntheticPdf(it, pages = 3) }
        val picked = File(folder("downloads"), "Picked Book.pdf").also { writeSyntheticPdf(it, pages = 5) }
        val pc = computer(claimed("pc"), books)
        val tabletData = claimed("tablet")
        val tablet = tablet(tabletData)
        pc.core.acervo.scan(books.path).value()
        pc.engine.setEnabled(true)
        tablet.engine.setEnabled(true)
        tablet.engine.pair(pc.engine.offerPairing().qrText)
        val bytes = picked.readBytes()
        val added = tablet.core.acervo.add(picked.name) { it.write(bytes, 0, bytes.size) }.value()
        val pull = suspend { pc.engine.syncNow(tablet.identity.deviceId) }

        eventually("both books on the computer") {
            pull()
            pc.books().size == 2
        }
        pc.core.acervo.ask(added.uid).value()
        eventually("the book of the tablet on the computer") {
            pc.books().single { it.uid == added.uid }.here
        }
        val received = File(books, "MIND").pdfs().single()
        assertContentEquals(bytes, received.readBytes())

        val mine = pc.books().single { it.uid != added.uid }.uid
        pc.core.acervo.remove(added.uid).value()
        pc.core.acervo.remove(mine).value()
        assertFalse(received.exists(), "what the app brought goes with the book")
        assertTrue(own.isFile, "a file of the person is never removed")
        eventually("the removal on the tablet") {
            tablet.engine.syncNow(pc.identity.deviceId)
            tablet.books().isEmpty() && File(tabletData, "books").pdfs().isEmpty()
        }
        assertEquals(listOf(own.name), books.pdfs().map { it.name })
    }

    @Test
    fun theSameBookOfTwoDevicesBecomesOneAndAThirdGetsItFromTheOneThatIsOn() = runBlocking<Unit> {
        val pcBooks = folder("library")
        val original = File(pcBooks, "Shared Book.pdf").also { writeSyntheticPdf(it, pages = 6) }
        val bytes = original.readBytes()
        val pc = computer(claimed("pc"), pcBooks)
        val tablet = tablet(claimed("tablet"))
        val laptopBooks = folder("laptop-library")
        val laptop = Device(claimed("laptop"), "laptop", scope, FolderBookFiles(folder("laptop-cache").path))
            .also { devices += it }
        laptop.core.acervo.useFolder(laptopBooks.path)
        pc.core.acervo.scan(pcBooks.path).value()
        tablet.core.acervo.add("Copy of it.pdf") { it.write(bytes, 0, bytes.size) }.value()
        listOf(pc, tablet, laptop).forEach { it.engine.setEnabled(true) }
        tablet.engine.pair(pc.engine.offerPairing().qrText)
        laptop.engine.pair(tablet.engine.offerPairing().qrText)

        eventually("one book held by both") {
            tablet.engine.syncNow(pc.identity.deviceId)
            pc.engine.syncNow(tablet.identity.deviceId)
            pc.book().let { it.here && it.elsewhere == listOf("tablet") } &&
                tablet.book().let { it.here && it.elsewhere == listOf("pc") }
        }
        assertEquals(pc.book().uid, tablet.book().uid)
        assertTrue(original.isFile)

        // With the computer off, the third device gets the book from the tablet.
        pc.engine.setEnabled(false)
        eventually("the book listed on the third device") {
            laptop.engine.syncNow(tablet.identity.deviceId)
            laptop.books().size == 1
        }
        laptop.core.acervo.ask(laptop.book().uid).value()
        eventually("the book on the third device") { laptop.book().here }
        assertContentEquals(bytes, File(laptopBooks, "MIND").pdfs().single().readBytes())
    }
}
