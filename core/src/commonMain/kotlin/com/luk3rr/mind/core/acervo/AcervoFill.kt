/*
 * Filename: acervo/AcervoFill.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.reader.PdfDocuments
import com.luk3rr.mind.core.reader.safeScale
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.AcervoWriter
import com.luk3rr.mind.core.store.BookCopyRow
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookRow
import kotlinx.coroutines.CancellationException

/** The widest cover that is kept, in pixels: a cover is small, so a scanned book of hundreds of pages costs little. */
private const val COVER_WIDTH = 360.0

/** What this device is called while synchronization did not say. */
private const val UNNAMED = "Este aparelho"

/** A book with its file on this device. */
internal class Held(val book: BookRow, val file: BookFileRow) {
    val path get() = pathOf(book, file)

    /** Whether the file is known to hold something else than the book does now. */
    fun isOtherVersion(): Boolean = file.hash != null && book.contentHash != null && file.hash != book.contentHash
}

/** The live books whose file is on this device. */
internal fun AcervoRows.held(): List<Held> {
    val fileOf = files.associateBy { it.bookUid }
    return books.filter { !it.deleted }.mapNotNull { book ->
        fileOf[book.uid]?.takeIf { it.status != BookStatus.MISSING }?.let { Held(book, it) }
    }
}

/**
 * What is read from the files of the books of this device, always outside the transaction that writes it: names,
 * covers and page counts, the hash that tells a content apart, and what the other devices are told.
 */
internal class AcervoFill(
    private val session: AcervoSession,
    private val files: BookFiles,
    private val pdfs: PdfDocuments?,
) {
    var deviceName: String = UNNAMED

    private suspend fun rows(): AcervoRows? = (session.read() as? Result.Ok)?.data?.first

    /** Reads, one book at a time, what the scan found: names and covers. */
    suspend fun readNewBooks(root: String, onProgress: (ScanProgress) -> Unit = {}) {
        val held = rows()?.held() ?: return
        val todo = held.filter {
            val file = it.file
            file.status == BookStatus.NEW ||
                (file.status == BookStatus.OK && (file.coverName == null || !files.hasCover(file.coverName)))
        }
        // Books read before the author was kept get it now, without drawing their cover again.
        val authorless = held.filter { it.book.author == null && !it.file.managed && it !in todo }
        val total = todo.size + authorless.size
        todo.forEachIndexed { index, entry ->
            onProgress(ScanProgress(ScanPhase.READING, index, total))
            val read = readBook(root, entry)
            session.changing { now ->
                // What came from another device keeps the name and the author it came with.
                if (!entry.file.managed) {
                    updateBook(entry.book.uid, entry.book.relPath, read.title, entry.book.contentHash)
                    saveAuthor(entry.book.uid, read.author)
                }
                saveFile(read.file.copy(seenAt = now))
            }
        }
        authorless.forEachIndexed { index, entry ->
            onProgress(ScanProgress(ScanPhase.READING, todo.size + index, total))
            val author = authorOf(files.calibreAuthor(root, entry.path), pdfAuthor(joinPath(root, entry.path)))
            session.changing { saveAuthor(entry.book.uid, author) }
        }
        onProgress(ScanProgress(ScanPhase.READING, total, total))
    }

    /**
     * Gives every book of this device whose file was not read yet its hash, one at a time; a book that had none takes
     * it as its content. Answers whether anything was read.
     */
    suspend fun identify(root: String): Boolean {
        val todo = rows()?.held().orEmpty().filter { it.file.hash == null }
        var read = false
        for (entry in todo) {
            // A file that is not as the catalog knows it waits for the scan.
            val stat = files.stat(root, entry.path)
            if (stat != null && stat.size == entry.file.size && stat.modifiedMs == entry.file.modifiedMs) {
                val hash = files.hash(root, entry.path)
                session.changing {
                    saveFile(entry.file.copy(hash = hash))
                    if (entry.book.contentHash == null) {
                        updateBook(entry.book.uid, entry.book.relPath, entry.book.title, hash)
                    }
                }
                read = true
            }
        }
        return read
    }

    /** Writes what the other devices need to show each book of this one, and that this device has its file. */
    suspend fun describe() {
        val rows = rows() ?: return
        val covers = rows.held().filter { it.book.coverHash == null && it.file.coverName != null }
            .mapNotNull { entry ->
                val name = checkNotNull(entry.file.coverName)
                files.readCover(name)?.let { entry.book.uid to (files.digest(it) to extensionOf(name)) }
            }.toMap()
        val missing = rows.held().any { it.book.size == null || (it.book.pages == null && it.file.pages != null) }
        if (covers.isEmpty() && !missing && copiesToWrite(rows).isEmpty()) return
        session.changing { now ->
            val current = rows()
            current.held().forEach { describeOne(it, covers[it.book.uid]) }
            copiesToWrite(current).forEach { (uid, mine) ->
                saveCopy(BookCopyRow(uid, current.device, deviceName, now, deleted = !mine))
            }
        }
    }

    private fun AcervoWriter.describeOne(entry: Held, cover: Pair<String, String>?) {
        val book = entry.book
        // A file that is not the version of the book says nothing about it.
        if (entry.isOtherVersion()) return
        describeBook(
            book.uid,
            book.size ?: entry.file.size.takeIf { it > 0 },
            book.pages ?: entry.file.pages,
            book.coverHash ?: cover?.first,
            book.coverExt ?: cover?.second,
        )
    }

    /** The books whose note of this device having the file is wrong, with whether it has it. */
    private fun copiesToWrite(rows: AcervoRows): List<Pair<String, Boolean>> {
        val held = rows.held().map { it.book.uid }.toSet()
        val mine = rows.copies.filter { it.device == rows.device }.associateBy { it.bookUid }
        return rows.books.filter { !it.deleted }.mapNotNull { book ->
            val here = book.uid in held
            val note = mine[book.uid]?.takeIf { !it.deleted }
            // A note made before the device had a name is written again with it.
            val renamed = here && note != null && deviceName != UNNAMED && note.deviceName != deviceName
            (book.uid to here).takeIf { here != (note != null) || renamed }
        }
    }

    /** The author the metadata of a PDF gives; `null` when it says none or cannot be read. */
    private suspend fun pdfAuthor(path: String): String? {
        val engine = pdfs ?: return null
        return try {
            engine.author(path)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (@Suppress("SwallowedException") refused: ExtractionException) {
            null
        } finally {
            engine.release(path)
        }
    }

    private class Read(val title: String, val author: String, val file: BookFileRow)

    private suspend fun readBook(root: String, entry: Held): Read {
        val relPath = entry.path
        val calibre = files.calibreTitle(root, relPath)
        val path = joinPath(root, relPath)
        entry.file.coverName?.let { files.deleteCover(it) }
        var status = BookStatus.OK
        var pdfTitle: String? = null
        var pdfAuthor: String? = null
        var pages: Int? = null
        var cover: Pair<String, ByteArray>? = null
        if (pdfs != null) {
            try {
                val sizes = pdfs.pageSizes(path)
                pages = sizes.size
                pdfTitle = pdfs.title(path)
                pdfAuthor = pdfs.author(path)
                cover = coverOf(root, relPath, sizes.firstOrNull())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (refused: ExtractionException) {
                status = if (refused.code == ErrorCode.PDF_PROTECTED) BookStatus.LOCKED else BookStatus.BROKEN
            } finally {
                pdfs.release(path)
            }
        }
        val name = cover?.let { (extension, bytes) ->
            coverName(entry.book.uid, entry.file.size, entry.file.modifiedMs, extension)
                .also { files.saveCover(it, bytes) }
        }
        val (title, source) = titleOf(calibre, pdfTitle, relPath)
        val author = authorOf(files.calibreAuthor(root, relPath), pdfAuthor)
        val file = entry.file.copy(status = status, pages = pages, coverName = name, titleSource = source)
        return Read(title, author, file)
    }

    /** The cover as `jpg` bytes from the Calibre file or `png` bytes from the first page. */
    private suspend fun coverOf(root: String, relPath: String, size: PageSize?): Pair<String, ByteArray>? {
        val calibre = files.calibreCover(root, relPath)
        if (calibre != null) return "jpg" to calibre
        if (pdfs == null || size == null) return null
        val scale = safeScale(COVER_WIDTH / size.width, size.width * size.height)
        return "png" to pdfs.draw(joinPath(root, relPath), 1, scale).png
    }
}
