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
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookFormatRow
import com.luk3rr.mind.core.store.BookRow
import kotlinx.coroutines.CancellationException

/** The widest cover that is kept, in pixels: a cover is small, so a scanned book of hundreds of pages costs little. */
private const val COVER_WIDTH = 360.0

/** What this device is called while synchronization did not say. */
internal const val UNNAMED = "Este aparelho"

/** One file of a book on this device, with what the catalog says of its format. */
internal class Held(val book: BookRow, val file: BookFileRow, val format: BookFormatRow?) {
    val path get() = pathOf(book, file)

    /** Whether the file is known to hold something else than the format of the book does now. */
    fun isOtherVersion(): Boolean = file.hash != null && format?.contentHash != null && file.hash != format.contentHash
}

/** The files of the live books that are on this device, the one that stands for each book first. */
internal fun AcervoRows.held(): List<Held> {
    val catalog = CatalogRows(this)
    return books.filter { !it.deleted }.flatMap { book ->
        val present = catalog.present(book.uid)
        BookFormats.ordered(present.map { it.format }).mapNotNull { name ->
            present.firstOrNull { it.format == name }
        }.map { Held(book, it, catalog.liveFormats(book.uid).firstOrNull { row -> row.format == it.format }) }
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

    /** Whether a file has to be read: it is new, or the picture of its cover is gone. */
    private suspend fun unread(file: BookFileRow): Boolean = when {
        file.status == BookStatus.NEW -> true
        file.status != BookStatus.OK -> false
        file.coverName == null -> file.format in BookFormats.READABLE
        else -> !files.hasCover(file.coverName)
    }

    /** Reads, one file at a time, what the scan found: names and covers. */
    suspend fun readNewBooks(root: String, onProgress: (ScanProgress) -> Unit = {}) {
        val held = rows()?.held() ?: return
        val primaries = held.distinctBy { it.book.uid }.map { it.book.uid to it.file.format }.toSet()
        val todo = held.filter { unread(it.file) }
        // Books read before the author was kept get it now, without drawing their cover again.
        val authorless = held.filter {
            it.book.author == null && !it.file.managed &&
                it.book.uid to it.file.format in primaries
        }
            .filter { entry -> todo.none { it.book.uid == entry.book.uid } }
        val total = todo.size + authorless.size
        todo.forEachIndexed { index, entry ->
            onProgress(ScanProgress(ScanPhase.READING, index, total))
            val read = readBook(root, entry)
            session.changing { now ->
                // Name and author come from the primary file; what came from another device keeps its own.
                if (!entry.file.managed && entry.book.uid to entry.file.format in primaries) {
                    updateBook(entry.book.uid, entry.book.relPath, read.title, entry.book.contentHash)
                    saveAuthor(entry.book.uid, read.author)
                }
                saveFile(read.file.copy(seenAt = now))
            }
        }
        authorless.forEachIndexed { index, entry ->
            onProgress(ScanProgress(ScanPhase.READING, todo.size + index, total))
            val pdf = if (entry.file.format in BookFormats.READABLE) pdfAuthor(joinPath(root, entry.path)) else null
            val author = authorOf(files.calibreAuthor(root, entry.path), pdf)
            session.changing { saveAuthor(entry.book.uid, author) }
        }
        onProgress(ScanProgress(ScanPhase.READING, total, total))
    }

    /**
     * Gives every file of this device that was not read yet its hash, one at a time; a format that had none takes it
     * as its content. Answers whether anything was read.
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
                    val format = entry.format ?: formatOfFile(entry)
                    if (format.contentHash == null) {
                        saveFormat(format.copy(size = entry.file.size, contentHash = hash))
                    }
                }
                read = true
            }
        }
        return read
    }

    /** Writes what the other devices need to show each book of this one, and which formats this device has. */
    suspend fun describe() {
        val rows = rows() ?: return
        val covers = rows.held().filter { it.book.coverHash == null && it.file.coverName != null }
            .distinctBy { it.book.uid }
            .mapNotNull { entry ->
                val name = checkNotNull(entry.file.coverName)
                files.readCover(name)?.let { entry.book.uid to (files.digest(it) to extensionOf(name)) }
            }.toMap()
        if (CatalogWrites(rows, covers, deviceName).pending("").isEmpty()) return
        session.changing { now ->
            val writer = this
            CatalogWrites(rows(), covers, deviceName).pending(now).forEach { it(writer) }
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

    private class Contents(
        val status: String = BookStatus.OK,
        val title: String? = null,
        val author: String? = null,
        val pages: Int? = null,
        val cover: Pair<String, ByteArray>? = null,
    )

    private suspend fun readBook(root: String, entry: Held): Read {
        val relPath = entry.path
        entry.file.coverName?.let { files.deleteCover(it) }
        val contents = if (entry.file.format in BookFormats.READABLE) {
            pdfContents(root, relPath, entry.file.format)
        } else {
            Contents(cover = coverOf(root, relPath, null))
        }
        val name = contents.cover?.let { (extension, bytes) ->
            coverName(entry.book.uid, entry.file.size, entry.file.modifiedMs, extension)
                .also { files.saveCover(it, bytes) }
        }
        val (title, source) = titleOf(files.calibreTitle(root, relPath), contents.title, relPath)
        val author = authorOf(files.calibreAuthor(root, relPath), contents.author)
        val file = entry.file.copy(
            status = contents.status,
            pages = contents.pages,
            coverName = name,
            titleSource = source,
        )
        return Read(title, author, file)
    }

    /** Reads the file itself; the pages of a flowing book depend on the screen, so they are not kept. */
    private suspend fun pdfContents(root: String, relPath: String, format: String): Contents {
        val engine = pdfs ?: return Contents()
        val path = joinPath(root, relPath)
        return try {
            val sizes = engine.pageSizes(path)
            Contents(
                BookStatus.OK,
                engine.title(path),
                engine.author(path),
                sizes.size.takeUnless { format in BookFormats.FLOWING },
                coverOf(root, relPath, sizes.firstOrNull()),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (refused: ExtractionException) {
            Contents(if (refused.code == ErrorCode.PDF_PROTECTED) BookStatus.LOCKED else BookStatus.BROKEN)
        } finally {
            engine.release(path)
        }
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
