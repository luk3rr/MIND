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
import com.luk3rr.mind.core.listing.NaturalOrder
import com.luk3rr.mind.core.reader.PdfDocuments
import com.luk3rr.mind.core.reader.reachedEnd
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookRow
import com.luk3rr.mind.core.store.BookStateRow
import kotlinx.coroutines.sync.Mutex

internal const val NOT_FOUND = "O livro não está no acervo."
private const val FILE_GONE = "Arquivo não encontrado."
private const val BUSY = "O acervo já está sendo reescaneado."
private const val UNREADABLE_FOLDER = "A pasta do acervo não está acessível."
private const val EMPTY_NAME = "O nome do livro não pode ficar vazio."

/** Where the picture of the cover of a book of another device is kept, when the book says it has one. */
internal fun coverOfOthers(book: BookRow): String? = book.coverHash?.let { "$it.${book.coverExt ?: "png"}" }

/** The name a book is shown with: the one the person gave, else the one its files give. */
internal fun shownTitle(book: BookRow) = book.customTitle ?: book.title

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
    private val fill = AcervoFill(session, files, pdfs)

    /** What books added to or removed from this device, and asked from the others, change. */
    val copies = AcervoCopies(session, files, pdfs, ids, fill)

    /** The folder of the books on this device: fixed by the platform, or the one the person chose. */
    var folder: String? = files.fixedRoot

    /** What the other devices call this one. */
    var deviceName: String
        get() = fill.deviceName
        set(name) {
            fill.deviceName = name
        }

    suspend fun freeSpace(): Long? = folder?.takeIf { files.accessible(it) }?.let { files.free(it) }

    private suspend fun view(book: BookRow, rows: AcervoRows): BookView {
        val file = rows.files.firstOrNull { it.bookUid == book.uid }
        val state = rows.states.firstOrNull { it.bookUid == book.uid }
        val pages = file?.pages ?: book.pages
        val opened = state?.takeIf { it.openedAt != null }
        val onDisk = BookView(
            uid = book.uid,
            title = shownTitle(book),
            relPath = pathOf(book, file),
            format = book.format,
            status = BookStatus.REMOTE,
            size = book.size ?: 0,
            modifiedMs = 0,
            pages = pages,
            coverReady = hasCover(book, file),
            titleSource = if (book.customTitle != null) TitleSource.CUSTOM else file?.titleSource ?: TitleSource.FILE,
            page = opened?.page?.let { if (pages != null) it.coerceIn(1, pages) else it },
            openedAt = opened?.openedAt,
            author = book.author.orEmpty(),
            hidden = book.hidden,
            renamed = book.customTitle != null,
            here = false,
            elsewhere = rows.copies.filter { it.bookUid == book.uid && !it.deleted && it.device != rows.device }
                .map { it.deviceName }.sortedWith(NaturalOrder),
            wished = book.uid in rows.wishes,
            read = rows.read[book.uid] == true,
        )
        return if (file == null) onDisk else withFile(onDisk, file)
    }

    /** What a book that this device has, or had, shows from its file. */
    private fun withFile(view: BookView, file: BookFileRow): BookView {
        val here = file.status != BookStatus.MISSING
        return view.copy(
            status = file.status,
            size = file.size.takeIf { it > 0 } ?: view.size,
            modifiedMs = file.modifiedMs,
            here = here,
            managed = here && file.managed,
        )
    }

    private suspend fun hasCover(book: BookRow, file: BookFileRow?): Boolean =
        file?.coverName != null || coverOfOthers(book)?.let { files.hasCover(it) } == true

    suspend fun load(root: String?): Result<CatalogView> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val (rows, canWrite) = read.data
        val root = root ?: folder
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
        val withFile = rows.files.map { it.bookUid }.toSet()
        val live = rows.books.count { !it.deleted && it.uid in withFile }
        // A mount point with nothing in it is what a disk that is not mounted looks like: trust nothing then.
        if (listing.pdfs.isEmpty() && live > 0) return Result.Ok(unavailable(live, listing))
        onProgress(ScanProgress(ScanPhase.COMPARING, 0, listing.pdfs.size))
        val plan = scan.plan(root, rows, listing)
        return when (val applied = session.changing { now -> plan.actions.forEach { it(this, now) } }) {
            is Result.Fail -> applied

            is Result.Ok -> {
                if (canWrite) {
                    fill.readNewBooks(root, onProgress)
                    fill.describe()
                }
                val books = live - plan.missing.size + plan.added.size
                Result.Ok(ScanReport(books, plan.added, plan.changed, plan.moved, plan.missing, listing.others))
            }
        }
    }

    private fun unavailable(live: Int, listing: Listing) =
        ScanReport(live, emptyList(), emptyList(), emptyList(), emptyList(), listing.others, folderUnavailable = true)

    suspend fun cover(uid: String): Result<ByteArray?> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val rows = read.data.first
        val name = rows.files.firstOrNull { it.bookUid == uid }?.coverName
            ?: rows.books.firstOrNull { it.uid == uid }?.let(::coverOfOthers)
        return Result.Ok(name?.let { files.readCover(it) })
    }

    suspend fun remove(uid: String): Result<EmptyOutput> = copies.removeFromCatalog(folder, uid)

    suspend fun resetProgress(uid: String): Result<EmptyOutput> = session.changing {
        saveState(BookStateRow(uid, 1, null, null, null))
        if (rows().read[uid] == true) saveRead(uid, false)
    }.let {
        if (it is Result.Fail) it else Result.Ok(EmptyOutput())
    }

    /** Marks a book as read, or as not read; where the person is in it stays. */
    suspend fun setRead(uid: String, read: Boolean): Result<EmptyOutput> = changingBook(uid) { saveRead(uid, read) }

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
        val file = rows.files.firstOrNull { it.bookUid == uid }
        val relPath = pathOf(book, file)
        val found = file?.let { files.stat(root, relPath) } ?: return fail(ErrorCode.FILE_MISSING, FILE_GONE)
        val edited = file.size != found.size || file.modifiedMs != found.modifiedMs
        val known = book.contentHash.takeUnless { edited }
        val hash = known ?: files.hash(root, relPath)
        if (hash != book.contentHash || edited) {
            session.changing { now ->
                updateBook(uid, book.relPath, book.title, hash)
                if (edited) {
                    describeBook(uid, null, null, null, null)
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
                            relPath,
                            hash,
                        ),
                    )
                } else {
                    saveFile(file.copy(hash = hash))
                }
            }
        }
        val state = rows.states.firstOrNull { it.bookUid == uid }
        return Result.Ok(
            OpenedBook(
                uid,
                joinPath(root, relPath),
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
        val rows = read.data.first
        val book = rows.books.firstOrNull { it.uid == uid && !it.deleted }
            ?: return fail(ErrorCode.VALIDATION_ERROR, NOT_FOUND)
        val file = rows.files.firstOrNull { it.bookUid == uid }
        val relPath = pathOf(book, file)
        val found = file?.let { files.stat(root, relPath) } ?: return fail(ErrorCode.FILE_MISSING, FILE_GONE)
        val version = "${found.size}-${found.modifiedMs}"
        return Result.Ok(BookLocation(joinPath(root, relPath), shownTitle(book), version))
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

    /** Remembers where the person is in a book, and that it was opened now; reaching its end marks it as read. */
    suspend fun saveState(uid: String, page: Int, zoom: Double?, continuous: Boolean?): Result<EmptyOutput> {
        val saved = session.changing { now ->
            val rows = rows()
            val book = rows.books.firstOrNull { it.uid == uid && !it.deleted } ?: return@changing
            val pages = rows.files.firstOrNull { it.bookUid == uid }?.pages ?: book.pages
            val before = rows.states.firstOrNull { it.bookUid == uid && it.openedAt != null }?.page
            if (reachedEnd(before, page, pages)) saveRead(uid, true)
            saveState(BookStateRow(uid, page.coerceAtLeast(1), zoom, continuous, now))
        }
        return if (saved is Result.Fail) saved else Result.Ok(EmptyOutput())
    }
}
