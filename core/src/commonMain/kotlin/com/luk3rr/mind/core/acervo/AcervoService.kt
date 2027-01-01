/*
 * Filename: acervo/AcervoService.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.clock.UTC
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.listing.NaturalOrder
import com.luk3rr.mind.core.reader.PdfDocuments
import com.luk3rr.mind.core.reader.TextPosition
import com.luk3rr.mind.core.reader.reachedEnd
import com.luk3rr.mind.core.reading.pagesRead
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookFormatRow
import com.luk3rr.mind.core.store.BookPositionRow
import com.luk3rr.mind.core.store.BookRow
import com.luk3rr.mind.core.store.BookStateRow
import kotlinx.coroutines.sync.Mutex

internal const val NOT_FOUND = "O livro não está no acervo."
private const val FILE_GONE = "Arquivo não encontrado."
private const val NOT_OPENED_YET = "Este formato ainda não é aberto pelo MIND."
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
    private val tz: TzOffset = UTC,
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

    private suspend fun view(book: BookRow, catalog: CatalogRows): BookView {
        val rows = catalog.rows
        val own = catalog.files(book.uid)
        val primary = catalog.primary(book.uid)
        val formats = catalog.formatNames(book)
        val format = primary?.format ?: BookFormats.opening(formats) ?: book.format
        val state = rows.states.firstOrNull { it.bookUid == book.uid }
        val pages = own.firstOrNull { it.format == BookFormats.PDF }?.pages ?: book.pages
        val opened = state?.takeIf { it.openedAt != null }
        val onDisk = BookView(
            uid = book.uid,
            title = shownTitle(book),
            relPath = pathOf(book, primary),
            format = format,
            status = BookStatus.REMOTE,
            size = catalog.format(book.uid, format)?.size ?: book.size ?: 0,
            modifiedMs = 0,
            pages = pages,
            coverReady = hasCover(book, own),
            titleSource = if (book.customTitle !=
                null
            ) {
                TitleSource.CUSTOM
            } else {
                primary?.titleSource ?: TitleSource.FILE
            },
            page = opened?.page?.let { if (pages != null) it.coerceIn(1, pages) else it },
            openedAt = opened?.openedAt,
            author = book.author.orEmpty(),
            hidden = book.hidden,
            renamed = book.customTitle != null,
            here = false,
            elsewhere = rows.copies.filter { it.bookUid == book.uid && !it.deleted && it.device != rows.device }
                .map { it.deviceName }.distinct().sortedWith(NaturalOrder),
            wished = book.uid in rows.wishes,
            read = rows.read[book.uid] == true,
            formats = formats,
            percent = catalog.percentOf(book.uid, primary?.format ?: format),
            copies = catalog.copiesOf(book, formats),
            wishedFormat = rows.wishedFormats[book.uid],
        )
        return if (primary == null) onDisk else withFiles(onDisk, primary, catalog.present(book.uid))
    }

    /** What a book that this device has, or had, shows from its files. */
    private fun withFiles(view: BookView, primary: BookFileRow, present: List<BookFileRow>): BookView {
        val here = present.isNotEmpty()
        val status = when {
            !here -> BookStatus.MISSING
            primary.format !in BookFormats.READABLE -> BookStatus.UNSUPPORTED
            else -> primary.status
        }
        return view.copy(
            status = status,
            size = primary.size.takeIf { it > 0 } ?: view.size,
            modifiedMs = primary.modifiedMs,
            here = here,
            managed = present.any { it.managed },
        )
    }

    private suspend fun hasCover(book: BookRow, own: List<BookFileRow>): Boolean =
        own.any { it.coverName != null } || coverOfOthers(book)?.let { files.hasCover(it) } == true

    suspend fun load(root: String?): Result<CatalogView> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val (rows, canWrite) = read.data
        val root = root ?: folder
        val available = root != null && files.accessible(root)
        val catalog = CatalogRows(rows)
        return Result.Ok(CatalogView(rows.books.filter { !it.deleted }.map { view(it, catalog) }, canWrite, available))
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
        if (listing.files.isEmpty() && live > 0) return Result.Ok(unavailable(live))
        onProgress(ScanProgress(ScanPhase.COMPARING, 0, listing.files.size))
        val plan = scan.plan(root, rows, listing)
        return when (val applied = session.changing { now -> plan.actions.forEach { it(this, now) } }) {
            is Result.Fail -> applied

            is Result.Ok -> {
                if (canWrite) {
                    fill.readNewBooks(root, onProgress)
                    fill.describe()
                }
                val books = live - plan.missing.size + plan.added.size
                Result.Ok(ScanReport(books, plan.added, plan.changed, plan.moved, plan.missing))
            }
        }
    }

    private fun unavailable(live: Int) =
        ScanReport(live, emptyList(), emptyList(), emptyList(), emptyList(), folderUnavailable = true)

    suspend fun cover(uid: String): Result<ByteArray?> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val rows = read.data.first
        val catalog = CatalogRows(rows)
        val name = catalog.primary(uid)?.coverName
            ?: catalog.files(uid).firstNotNullOfOrNull { it.coverName }
            ?: rows.books.firstOrNull { it.uid == uid }?.let(::coverOfOthers)
        return Result.Ok(name?.let { files.readCover(it) })
    }

    suspend fun remove(uid: String): Result<EmptyOutput> = copies.removeFromCatalog(folder, uid)

    suspend fun resetProgress(uid: String): Result<EmptyOutput> = session.changing {
        saveState(BookStateRow(uid, 1, null, null, null))
        rows().positions.filter {
            it.bookUid == uid
        }.forEach { savePosition(BookPositionRow(uid, it.format, 0, 0, 0.0)) }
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
        val catalog = CatalogRows(rows)
        val view = view(book, catalog)
        return Result.Ok(BookDetails(view, catalog.format(uid, view.format)?.contentHash, view.titleSource))
    }

    /** The format the person asked to open each book with, when it is not the usual one. */
    private val chosen = mutableMapOf<String, String>()

    /** Makes [uid] open with [format], or with the usual one for `null`. */
    fun openWith(uid: String, format: String?) {
        if (format == null) chosen.remove(uid) else chosen[uid] = format
    }

    /** The file of a book the reader opens, and why there is none when there is not. */
    private fun readableFile(catalog: CatalogRows, uid: String): Result<BookFileRow> {
        val asked = chosen[uid]
        val readable = catalog.files(uid).filter { it.format in BookFormats.READABLE }
            .sortedWith(compareBy({ it.format != asked }, { BookFormats.ALL.indexOf(it.format) }))
        val file = readable.firstOrNull { it.status != BookStatus.MISSING } ?: readable.firstOrNull()
        return when {
            file != null -> Result.Ok(file)
            catalog.present(uid).isEmpty() -> fail(ErrorCode.FILE_MISSING, FILE_GONE)
            else -> fail(ErrorCode.UNSUPPORTED_FILE, NOT_OPENED_YET)
        }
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
        val catalog = CatalogRows(rows)
        val chosen = readableFile(catalog, uid)
        if (chosen !is Result.Ok) return chosen as Result.Fail
        val file = chosen.data
        val relPath = pathOf(book, file)
        val found = files.stat(root, relPath) ?: return fail(ErrorCode.FILE_MISSING, FILE_GONE)
        val edited = file.size != found.size || file.modifiedMs != found.modifiedMs
        val format = catalog.format(uid, file.format)
        val known = format?.contentHash.takeUnless { edited }
        if (known == null) {
            val hash = files.hash(root, relPath)
            val row = BookFormatRow(uid, file.format, found.size, hash, relPath.substringAfterLast('/'))
            session.changing { now ->
                saveFormat(row)
                if (edited) {
                    describeBook(uid, null, null, null, null)
                    saveFile(edited(file, found, now, relPath, hash))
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
                file.format,
                rows.positions.firstOrNull { it.bookUid == uid && it.format == file.format }
                    ?.let { TextPosition(it.chapter, it.offset) },
            ),
        )
    }

    private fun edited(file: BookFileRow, found: FoundFile, now: String, relPath: String, hash: String) = BookFileRow(
        file.bookUid,
        found.size,
        found.modifiedMs,
        BookStatus.NEW,
        null,
        null,
        TitleSource.FILE,
        now,
        relPath,
        hash,
        format = file.format,
    )

    /** Where a book is on disk now and which state of the file this is, without reading the file. */
    suspend fun locate(root: String, uid: String): Result<BookLocation> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val rows = read.data.first
        val book = rows.books.firstOrNull { it.uid == uid && !it.deleted }
            ?: return fail(ErrorCode.VALIDATION_ERROR, NOT_FOUND)
        val chosen = readableFile(CatalogRows(rows), uid)
        if (chosen !is Result.Ok) return chosen as Result.Fail
        val relPath = pathOf(book, chosen.data)
        val found = files.stat(root, relPath) ?: return fail(ErrorCode.FILE_MISSING, FILE_GONE)
        val version = "${found.size}-${found.modifiedMs}"
        return Result.Ok(BookLocation(joinPath(root, relPath), shownTitle(book), version, chosen.data.format))
    }

    suspend fun canWrite() = session.canWrite()

    fun <T> unsupported(): Result<T> = fail(ErrorCode.UNSUPPORTED_FILE, NOT_OPENED_YET)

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
            val pdf = rows.files.firstOrNull { it.bookUid == uid && it.format == BookFormats.PDF }
            val pages = pdf?.pages ?: book.pages
            val before = rows.states.firstOrNull { it.bookUid == uid && it.openedAt != null }?.page
            if (reachedEnd(before, page, pages) && rows.read[uid] != true) saveRead(uid, true)
            pagesRead(before, page, pages)?.let { addPages(uid, StudyDay.of(nowMs(), tz), it) }
            saveState(BookStateRow(uid, page.coerceAtLeast(1), zoom, continuous, now))
        }
        return if (saved is Result.Fail) saved else Result.Ok(EmptyOutput())
    }

    /**
     * Remembers where the person is in a flowing book: the place in the text, which the other devices read, and how far
     * into the book it is. Coming to the end marks the book as read.
     */
    suspend fun savePlace(place: BookPositionRow, page: Int, continuous: Boolean?): Result<EmptyOutput> {
        val saved = session.changing { now ->
            val rows = rows()
            if (rows.books.none { it.uid == place.bookUid && !it.deleted }) return@changing
            val before = rows.positions.firstOrNull { it.bookUid == place.bookUid && it.format == place.format }
            val finished = place.fraction >= 1.0 && (before?.fraction ?: 0.0) < 1.0
            if (finished && rows.read[place.bookUid] != true) saveRead(place.bookUid, true)
            val last = rows.states.firstOrNull { it.bookUid == place.bookUid && it.openedAt != null }?.page
            pagesRead(last, page, null)?.let { addPages(place.bookUid, StudyDay.of(nowMs(), tz), it) }
            savePosition(place)
            saveState(BookStateRow(place.bookUid, page, null, continuous, now))
        }
        return if (saved is Result.Fail) saved else Result.Ok(EmptyOutput())
    }
}
