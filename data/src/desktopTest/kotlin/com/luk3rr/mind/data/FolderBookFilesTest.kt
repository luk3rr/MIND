/*
 * Filename: FolderBookFilesTest.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.ByteSink
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun ByteSink.write(text: String) = text.encodeToByteArray().let { write(it, 0, it.size) }

/** The folder of the books over real files, in folders that are removed after each test. */
class FolderBookFilesTest {
    private val data = scratchFolder("mind-books-data")
    private val library = scratchFolder("mind-books")
    private val root = library.absolutePath
    private val files = FolderBookFiles(data.absolutePath)

    @AfterTest
    fun remove() {
        data.deleteRecursively()
        library.deleteRecursively()
    }

    private fun hashOf(text: String) = files.digest(text.encodeToByteArray())

    @Test
    fun aNewFileNeverWritesOverOneThatIsThereAndIsNotListedWhileItArrives() = runBlocking {
        File(library, "MIND").mkdirs()
        File(library, "MIND/Book.pdf").writeText("the person's")
        val hash = hashOf("arrived")
        files.appendPart(root, hash).use { it.write("arri") }
        assertEquals(4L, files.partLength(root, hash))
        assertEquals(listOf(hash), files.parts(root))
        assertEquals(listOf("MIND/Book.pdf"), files.list(root)?.files?.map { it.relPath })
        files.appendPart(root, hash).use { it.write("ved") }
        val found = files.finishPart(root, hash, 7, "../../Book.pdf")
        assertEquals("MIND/Book (2).pdf", found?.relPath)
        assertEquals("the person's", File(library, "MIND/Book.pdf").readText())
        assertEquals("arrived", File(library, "MIND/Book (2).pdf").readText())
        assertEquals(emptyList(), files.parts(root))
    }

    @Test
    fun aDownloadThatDoesNotMatchIsThrownAway() = runBlocking {
        val hash = hashOf("right")
        files.appendPart(root, hash).use { it.write("wrong") }
        assertNull(files.finishPart(root, hash, 5, "x.pdf"))
        assertEquals(0L, files.partLength(root, hash))
        assertEquals(emptyList(), files.list(root)?.files)
    }

    @Test
    fun anAddedFileGetsANameEveryPlatformTakesInAFixedFolder() = runBlocking {
        val fixed = File(data, "books").absolutePath
        val tablet = FolderBookFiles(data.absolutePath, fixedRoot = fixed, receivedFolder = "")
        assertEquals(true, tablet.accessible(fixed))
        val found = tablet.import(fixed, " .a:b*c?.PDF ") { it.write("content") }
        assertEquals("a b c.pdf", found.relPath)
        assertEquals(7L, found.size)
        tablet.delete(fixed, found.relPath)
        assertEquals(emptyList(), tablet.list(fixed)?.files)
    }

    @Test
    fun everyBookFormatIsListedWithTheFoldersThatHoldOneBook() = runBlocking {
        File(library, "A/Title").mkdirs()
        File(library, "A/Title/metadata.opf").writeText("<package/>")
        listOf("A/Title/t.pdf", "A/Title/t.EPUB", "A/Title/cover.jpg", "b.mobi", "c.azw3", "d.djvu", "e.txt")
            .forEach { File(library, it).writeText("x") }
        val listing = checkNotNull(files.list(root))
        assertEquals(
            listOf("A/Title/t.EPUB", "A/Title/t.pdf", "b.mobi", "c.azw3", "d.djvu"),
            listing.files.map { it.relPath }.sorted(),
        )
        assertEquals(setOf("A/Title"), listing.bookFolders)
    }

    @Test
    fun aDownloadedFileKeepsTheExtensionOfItsFormat() = runBlocking {
        File(library, "MIND").mkdirs()
        val hash = hashOf("epub bytes")
        files.appendPart(root, hash).use { it.write("epub bytes") }
        assertEquals("MIND/Um livro.epub", files.finishPart(root, hash, 10, "Um livro.epub")?.relPath)
    }
}
