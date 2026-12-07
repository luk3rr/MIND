/*
 * Filename: acervo/AcervoService.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.reader.PdfDocuments
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookRow
import com.luk3rr.mind.core.store.BookStateRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex

/** The widest cover that is kept, in pixels: a cover is small, so a scanned book of hundreds of pages costs little. */
private const val COVER_WIDTH = 360.0
private const val MIN_SCALE = 0.05
private const val NOT_FOUND = "O livro não está no acervo."
private const val FILE_GONE = "Arquivo não encontrado."
private const val BUSY = "O acervo já está sendo reescaneado."
private const val UNREADABLE_FOLDER = "A pasta do acervo não está acessível."
private const val EMPTY_NAME = "O nome do livro não pode ficar vazio."

/** The name a book is shown with: the one the person gave, else the one its files give. */
private fun shownTitle(book: BookRow) = book.customTitle ?: book.title

/**
 * The catalog of books: scanning a folder, what the screen shows of each book, and where the person is in each. The
 * folder is given with each call (the catalog never stores it); the files of the folder are only read.
 */
@Suppress("TooManyFunctions") // one function per thing the person can do with the catalog
internal class AcervoService(
    private val session: AcervoSession,
    private val files: BookFiles,
    private val pdfs: PdfDocuments?,
    private val ids: IdSource,
    private val nowMs: Clock,
) {
    private val scanning = Mutex()
    private val scan = AcervoScan(files, ids)

    private fun view(book: BookRow, rows: AcervoRows): BookView {
        val file = rows.files.firstOrNull { it.bookUid == book.uid }
        val state = rows.states.firstOrNull { it.bookUid == book.uid }
        val pages = file?.pages
        val opened = state?.takeIf { it.openedAt != null }
        return BookView(
            uid = book.uid,
            title = shownTitle(book),
            relPath = book.relPath,
            format = book.format,
            status = file?.status ?: BookStatus.NEW,
            size = file?.size ?: 0,
            modifiedMs = file?.modifiedMs ?: 0,
            pages = pages,
            coverReady = file?.coverName != null,
            titleSource = if (book.customTitle != null) TitleSource.CUSTOM else file?.titleSource ?: TitleSource.FILE,
            page = opened?.page?.let { if (pages != null) it.coerceIn(1, pages) else it },
            openedAt = opened?.openedAt,
            author = book.author.orEmpty(),
            hidden = book.hidden,
            renamed = book.customTitle != null,
        )
    }

    suspend fun load(root: String?): Result<CatalogView> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val (rows, canWrite) = read.data
        val available = root != null && files.accessible(root)
        return Result.Ok(CatalogView(rows.books.filter { !it.deleted }.map { view(it, rows) }, canWrite, available))
    }

    suspend fun scan(root: String, onProgress: (ScanProgress) -> Unit): Result<ScanReport> {
        if (!scanning.tryLock()) return fail(ErrorCode.VALIDATION_ERROR, BUSY)
        try {
            return scanning(root, onProgress)
        } finally {
            scanning.unlock()
        }
    }

    private suspend fun scanning(root: String, onProgress: (ScanProgress) -> Unit): Result<ScanReport> {
        onProgress(ScanProgress(ScanPhase.LISTING, 0, 0))
        val listing = files.list(root) ?: return fail(ErrorCode.FILE_MISSING, UNREADABLE_FOLDER)
        return when (val read = session.read()) {
            is Result.Fail -> read
            is Result.Ok -> compared(root, listing, read.data.first, read.data.second, onProgress)
        }
    }

    private suspend fun compared(
        root: String,
        listing: Listing,
        rows: AcervoRows,
        canWrite: Boolean,
        onProgress: (ScanProgress) -> Unit,
    ): Result<ScanReport> {
        val live = rows.books.count { !it.deleted }
        // A mount point with nothing in it is what a disk that is not mounted looks like: trust nothing then.
        if (listing.pdfs.isEmpty() && live > 0) return Result.Ok(unavailable(live, listing))
        onProgress(ScanProgress(ScanPhase.COMPARING, 0, listing.pdfs.size))
        val plan = scan.plan(root, rows, listing)
        return when (val applied = session.changing { now -> plan.actions.forEach { it(this, now) } }) {
            is Result.Fail -> applied

            is Result.Ok -> {
                if (canWrite) readNewBooks(root, onProgress)
                val books = live - plan.missing.size + plan.added.size
                Result.Ok(ScanReport(books, plan.added, plan.changed, plan.moved, plan.missing, listing.others))
            }
        }
    }

    private fun unavailable(live: Int, listing: Listing) =
        ScanReport(live, emptyList(), emptyList(), emptyList(), emptyList(), listing.others, folderUnavailable = true)

    /** Reads, one book at a time and outside the transaction of the scan, what the scan found: names and covers. */
    private suspend fun readNewBooks(root: String, onProgress: (ScanProgress) -> Unit) {
        val rows = (session.read() as? Result.Ok)?.data?.first ?: return
        val live = rows.books.filter { !it.deleted }
        val fileOf = rows.files.associateBy { it.bookUid }
        val todo = live.filter { book ->
            val file = fileOf[book.uid] ?: return@filter false
            file.status == BookStatus.NEW ||
                (file.status == BookStatus.OK && (file.coverName == null || !files.hasCover(file.coverName)))
        }
        // Books read before the author was kept get it now, without drawing their cover again.
        val authorless = live.filter { it.author == null && it !in todo && fileOf[it.uid] != null }
        val total = todo.size + authorless.size
        todo.forEachIndexed { index, book ->
            onProgress(ScanProgress(ScanPhase.READING, index, total))
            val file = checkNotNull(fileOf[book.uid])
            val read = readBook(root, book, file)
            session.changing { now ->
                updateBook(book.uid, book.relPath, read.title, book.contentHash)
                saveAuthor(book.uid, read.author)
                saveFile(read.file.copy(seenAt = now))
            }
        }
        authorless.forEachIndexed { index, book ->
            onProgress(ScanProgress(ScanPhase.READING, todo.size + index, total))
            val author = authorOf(files.calibreAuthor(root, book.relPath), pdfAuthor(joinPath(root, book.relPath)))
            session.changing { saveAuthor(book.uid, author) }
        }
        onProgress(ScanProgress(ScanPhase.READING, total, total))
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

    private suspend fun readBook(root: String, book: BookRow, file: BookFileRow): Read {
        val calibre = files.calibreTitle(root, book.relPath)
        val path = joinPath(root, book.relPath)
        file.coverName?.let { files.deleteCover(it) }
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
                cover = coverOf(root, book, sizes.firstOrNull()?.width)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (refused: ExtractionException) {
                status = if (refused.code == ErrorCode.PDF_PROTECTED) BookStatus.LOCKED else BookStatus.BROKEN
            } finally {
                pdfs.release(path)
            }
        }
        val name = cover?.let { (extension, bytes) ->
            coverName(book.uid, file.size, file.modifiedMs, extension).also { files.saveCover(it, bytes) }
        }
        val (title, source) = titleOf(calibre, pdfTitle, book.relPath)
        val author = authorOf(files.calibreAuthor(root, book.relPath), pdfAuthor)
        return Read(title, author, file.copy(status = status, pages = pages, coverName = name, titleSource = source))
    }

    /** The cover as `jpg` bytes from the Calibre file or `png` bytes from the first page. */
    private suspend fun coverOf(root: String, book: BookRow, width: Double?): Pair<String, ByteArray>? {
        val calibre = files.calibreCover(root, book.relPath)
        if (calibre != null) return "jpg" to calibre
        if (pdfs == null || width == null) return null
        val scale = (COVER_WIDTH / width).coerceAtLeast(MIN_SCALE)
        return "png" to pdfs.draw(joinPath(root, book.relPath), 1, scale).png
    }

    suspend fun cover(uid: String): Result<ByteArray?> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val name = read.data.first.files.firstOrNull { it.bookUid == uid }?.coverName
        return Result.Ok(name?.let { files.readCover(it) })
    }

    suspend fun remove(uid: String): Result<EmptyOutput> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val file = read.data.first.files.firstOrNull { it.bookUid == uid }
        if (read.data.first.books.none {
                it.uid == uid && !it.deleted
            }
        ) {
            return fail(ErrorCode.VALIDATION_ERROR, NOT_FOUND)
        }
        val removed = session.changing { now -> deleteBook(uid, now) }
        if (removed is Result.Fail) return removed
        file?.coverName?.let { files.deleteCover(it) }
        return Result.Ok(EmptyOutput())
    }

    suspend fun resetProgress(uid: String): Result<EmptyOutput> =
        session.changing { saveState(BookStateRow(uid, 1, null, null, null)) }.let {
            if (it is Result.Fail) it else Result.Ok(EmptyOutput())
        }

    suspend fun details(uid: String): Result<BookDetails> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val rows = read.data.first
        val book =
            rows.books.firstOrNull { it.uid == uid && !it.deleted }
                ?: return fail(ErrorCode.VALIDATION_ERROR, NOT_FOUND)
        val view = view(book, rows)
        return Result.Ok(BookDetails(view, book.contentHash, view.titleSource))
    }

    /**
     * Gets a book ready to be read: where its file is, and where the person was. The hash of the content is made now
     * when it is not known, and a file that changed since the scan is taken as edited right here.
     */
    suspend fun open(root: String, uid: String): Result<OpenedBook> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val rows = read.data.first
        val book =
            rows.books.firstOrNull { it.uid == uid && !it.deleted }
                ?: return fail(ErrorCode.VALIDATION_ERROR, NOT_FOUND)
        val found = files.stat(root, book.relPath) ?: return fail(ErrorCode.FILE_MISSING, FILE_GONE)
        val file = rows.files.firstOrNull { it.bookUid == uid }
        val edited = file != null && (file.size != found.size || file.modifiedMs != found.modifiedMs)
        val known = book.contentHash.takeUnless { edited }
        val hash = known ?: files.hash(root, book.relPath)
        if (hash != book.contentHash || edited) {
            session.changing { now ->
                updateBook(uid, book.relPath, book.title, hash)
                if (edited) {
                    saveFile(
                        BookFileRow(
                            uid,
                            found.size,
                            found.modifiedMs,
                            BookStatus.NEW,
                            null,
                            null,
                            TitleSource.FILE,
                            now,
                        ),
                    )
                }
            }
        }
        val state = rows.states.firstOrNull { it.bookUid == uid }
        return Result.Ok(
            OpenedBook(
                uid,
                joinPath(root, book.relPath),
                shownTitle(book),
                state?.page ?: 1,
                state?.zoom,
                state?.continuous,
            ),
        )
    }

    /** Where a book is on disk now and which state of the file this is, without reading the file. */
    suspend fun locate(root: String, uid: String): Result<BookLocation> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val book = read.data.first.books.firstOrNull { it.uid == uid && !it.deleted }
            ?: return fail(ErrorCode.VALIDATION_ERROR, NOT_FOUND)
        val found = files.stat(root, book.relPath) ?: return fail(ErrorCode.FILE_MISSING, FILE_GONE)
        val version = "${found.size}-${found.modifiedMs}"
        return Result.Ok(BookLocation(joinPath(root, book.relPath), shownTitle(book), version))
    }

    suspend fun canWrite() = session.canWrite()

    /** Gives a book the name the person chose, which no scan changes; `null` goes back to the name of its files. */
    suspend fun rename(uid: String, title: String?): Result<EmptyOutput> {
        val name = title?.trim()
        if (name != null && name.isEmpty()) return fail(ErrorCode.VALIDATION_ERROR, EMPTY_NAME)
        return changingBook(uid) { renameBook(uid, name) }
    }

    /** Keeps a book out of the catalog unless the person asks for the hidden ones, or brings it back. */
    suspend fun setHidden(uid: String, hidden: Boolean): Result<EmptyOutput> =
        changingBook(uid) { hideBook(uid, hidden) }

    private suspend fun changingBook(
        uid: String,
        change: com.luk3rr.mind.core.store.AcervoWriter.() -> Unit,
    ): Result<EmptyOutput> {
        var found = false
        val changed = session.changing {
            found = rows().books.any { it.uid == uid && !it.deleted }
            if (found) change()
        }
        return when {
            changed is Result.Fail -> changed
            !found -> fail(ErrorCode.VALIDATION_ERROR, NOT_FOUND)
            else -> Result.Ok(EmptyOutput())
        }
    }

    /** Remembers where the person is in a book, and that it was opened now. */
    suspend fun saveState(uid: String, page: Int, zoom: Double?, continuous: Boolean?): Result<EmptyOutput> {
        val saved = session.changing { now ->
            if (rows().books.none { it.uid == uid && !it.deleted }) return@changing
            saveState(BookStateRow(uid, page.coerceAtLeast(1), zoom, continuous, now))
        }
        return if (saved is Result.Fail) saved else Result.Ok(EmptyOutput())
    }
}
