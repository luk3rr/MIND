/*
 * Filename: acervo/AcervoCopies.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.reader.PdfDocuments
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.AcervoWriter
import com.luk3rr.mind.core.store.BookCopyRow
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookFormatRow
import com.luk3rr.mind.core.store.BookRow
import com.luk3rr.mind.core.store.BookStateRow
import com.luk3rr.mind.core.sync.ByteSink
import kotlinx.coroutines.CancellationException

private const val NO_FOLDER = "Escolha a pasta do Acervo neste aparelho primeiro."
private const val NOT_PDF = "O Acervo guarda só livros em PDF."
private const val NOT_MANAGED = "Só dá para remover as cópias que o MIND guardou neste aparelho."
private const val CHANGED = "O arquivo foi alterado depois de guardado pelo MIND. Se quiser, apague-o pela pasta."
private const val NOT_WRITABLE = "O acervo está somente para leitura: nada foi alterado."

/** A book this device asked for and does not have: what to fetch and the name to keep it under. */
data class WantedBook(val uid: String, val title: String, val hash: String, val size: Long, val name: String)

/** The picture of a cover another device has and this one does not. */
data class MissingCover(val uid: String, val hash: String, val name: String)

/** A file of this device another may ask for. */
data class ServedBook(val relPath: String)

/** What happened to a PDF that was added: whether the catalog already had its content. */
data class AddedBook(val uid: String, val known: Boolean)

/** The copies of the books across devices: adding, asking, removing, and keeping the catalog straight after both. */
@Suppress("TooManyFunctions") // one function per thing that happens to a copy
internal class AcervoCopies(
    private val session: AcervoSession,
    private val files: BookFiles,
    private val pdfs: PdfDocuments?,
    private val ids: IdSource,
    private val fill: AcervoFill,
) {
    private suspend fun rows(): AcervoRows? = (session.read() as? Result.Ok)?.data?.first

    /** Whether the file of [file] at [relPath] is as the app left it, so removing it loses nothing of the person's. */
    private suspend fun untouched(root: String, relPath: String, file: BookFileRow): Boolean {
        val stat = files.stat(root, relPath) ?: return false
        return stat.size == file.size && stat.modifiedMs == file.modifiedMs
    }

    private suspend fun deleteIfApps(root: String, relPath: String, file: BookFileRow) {
        if (file.managed && untouched(root, relPath, file)) files.delete(root, relPath)
    }

    /** Takes a book out of the catalog; a file goes with it only when the app made it and it did not change. */
    suspend fun removeFromCatalog(root: String?, uid: String): Result<EmptyOutput> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val rows = read.data.first
        val book = rows.books.firstOrNull { it.uid == uid && !it.deleted }
            ?: return fail(ErrorCode.VALIDATION_ERROR, NOT_FOUND)
        val own = rows.files.filter { it.bookUid == uid }
        val removed = session.changing { now ->
            deleteBook(uid, now)
            saveWish(uid, null)
        }
        if (removed is Result.Fail) return removed
        own.forEach { file ->
            file.coverName?.let { files.deleteCover(it) }
            if (root != null) deleteIfApps(root, pathOf(book, file), file)
        }
        return Result.Ok(EmptyOutput())
    }

    /**
     * Asks for a file of a book, of [format] or of the one that opens; it is kept until it arrives or the person
     * cancels. A book is asked for one format at a time.
     */
    suspend fun wish(uid: String, root: String?, format: String? = null): Result<EmptyOutput> {
        if (root == null) return fail(ErrorCode.VALIDATION_ERROR, NO_FOLDER)
        val saved = session.changing { now -> saveWish(uid, now, format) }
        return if (saved is Result.Fail) saved else Result.Ok(EmptyOutput())
    }

    suspend fun cancel(uid: String): Result<EmptyOutput> {
        val saved = session.changing { saveWish(uid, null) }
        return if (saved is Result.Fail) saved else Result.Ok(EmptyOutput())
    }

    /**
     * Deletes the copies the app keeps on this device, or only that of [format]; the book stays in the catalog, with
     * where the person was.
     */
    suspend fun removeCopy(root: String?, uid: String, format: String? = null): Result<EmptyOutput> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        if (!read.data.second) return fail(ErrorCode.VALIDATION_ERROR, NOT_WRITABLE)
        val rows = read.data.first
        val book = rows.books.firstOrNull { it.uid == uid && !it.deleted }
            ?: return fail(ErrorCode.VALIDATION_ERROR, NOT_FOUND)
        val own = rows.files.filter { it.bookUid == uid && it.managed && (format == null || it.format == format) }
        if (root == null || own.isEmpty()) return fail(ErrorCode.VALIDATION_ERROR, NOT_MANAGED)
        if (own.any { !untouched(root, pathOf(book, it), it) }) return fail(ErrorCode.VALIDATION_ERROR, CHANGED)
        own.forEach { file ->
            keepCover(book, file)
            files.delete(root, pathOf(book, file))
        }
        val saved = session.changing { now ->
            own.forEach { file ->
                removeFile(uid, file.format)
                saveCopy(BookCopyRow(uid, device(), fill.deviceName, now, deleted = true, file.format))
            }
        }
        return if (saved is Result.Fail) saved else Result.Ok(EmptyOutput())
    }

    /** Keeps the picture of the cover of a book whose file leaves, under the name the other devices know it by. */
    private suspend fun keepCover(book: BookRow, file: BookFileRow) {
        val name = coverOfOthers(book) ?: return
        val bytes = file.coverName?.let { files.readCover(it) } ?: return
        if (!files.hasCover(name) && files.digest(bytes) == book.coverHash) files.saveCover(name, bytes)
    }

    /**
     * Adds a PDF of this device: a new file under the folder of the books, then a book for it, unless the catalog has
     * one with that content (which then gets the file, or already had it and nothing is kept).
     */
    suspend fun add(root: String?, name: String, write: suspend (ByteSink) -> Unit): Result<AddedBook> {
        if (root == null) return fail(ErrorCode.VALIDATION_ERROR, NO_FOLDER)
        if (extensionOf(name) != "pdf") return fail(ErrorCode.UNSUPPORTED_FILE, NOT_PDF)
        if (!session.canWrite()) return fail(ErrorCode.VALIDATION_ERROR, NOT_WRITABLE)
        val found = files.import(root, name, write)
        val hash = files.hash(root, found.relPath)
        val title = pdfTitle(joinPath(root, found.relPath))
        var added: AddedBook? = null
        var duplicate = false
        val saved = session.changing { now ->
            val rows = rows()
            val same = rows.withContent(hash).firstOrNull()
            val uid = same?.uid ?: ids.newId()
            duplicate = same != null && rows.files.any { it.bookUid == uid && it.format == BookFormats.PDF }
            added = AddedBook(uid, known = same != null)
            if (!duplicate) {
                val shown = title?.trim()?.takeIf { it.isNotEmpty() } ?: fileTitle(name)
                if (same == null) insertBook(newBook(uid, name, shown, found, now))
                keepAdded(uid, name, found, hash, now)
            }
        }
        if (saved is Result.Fail || duplicate) files.delete(root, found.relPath)
        if (saved is Result.Fail) return saved
        fill.readNewBooks(root)
        fill.describe()
        return Result.Ok(checkNotNull(added))
    }

    private fun newBook(uid: String, name: String, title: String, found: FoundFile, now: String) =
        BookRow(uid, name, BookFormats.PDF, title, null, now, deleted = false, size = found.size)

    /** Makes the new file of a PDF the one of the book [uid]. */
    private fun AcervoWriter.keepAdded(uid: String, name: String, found: FoundFile, hash: String, now: String) {
        if (!hasFormat(uid, BookFormats.PDF)) {
            saveFormat(BookFormatRow(uid, BookFormats.PDF, found.size, hash, name))
        }
        saveFile(arrived(uid, found, hash, now))
        saveWish(uid, null)
    }

    private fun arrived(uid: String, found: FoundFile, hash: String, now: String) = BookFileRow(
        uid,
        found.size,
        found.modifiedMs,
        BookStatus.NEW,
        null,
        null,
        TitleSource.FILE,
        now,
        found.relPath,
        hash,
        managed = true,
        format = formatOf(found.relPath),
    )

    /** The live books with a format of the content [hash]. */
    private fun AcervoRows.withContent(hash: String): List<BookRow> {
        val uids = formats.filter { it.deletedAt == null && it.contentHash == hash }.map { it.bookUid }.toSet()
        return books.filter { !it.deleted && it.uid in uids }
    }

    private fun AcervoWriter.hasFormat(uid: String, format: String) =
        CatalogRows(rows()).liveFormats(uid).any { it.format == format }

    private suspend fun pdfTitle(path: String): String? {
        val engine = pdfs ?: return null
        return try {
            engine.title(path)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (@Suppress("SwallowedException") refused: ExtractionException) {
            null
        } finally {
            engine.release(path)
        }
    }

    /**
     * Takes the downloaded file of a book it asked for: the copy of an older version the app had goes away, the book
     * is read and the other devices are told this one has it.
     */
    suspend fun receive(root: String, uid: String, found: FoundFile, hash: String) {
        val format = formatOf(found.relPath)
        val before = rows()?.held()?.firstOrNull { it.book.uid == uid && it.file.format == format }
        val saved = session.changing { now ->
            if (!hasFormat(uid, format)) {
                saveFormat(BookFormatRow(uid, format, found.size, hash, found.relPath.substringAfterLast('/')))
            }
            saveFile(arrived(uid, found, hash, now))
            saveWish(uid, null)
        }
        if (saved is Result.Fail) {
            files.delete(root, found.relPath)
            return
        }
        if (before != null && before.path != found.relPath) deleteIfApps(root, before.path, before.file)
        fill.readNewBooks(root)
        fill.describe()
    }

    /**
     * Puts the catalog of this device straight after what came from the others: files of removed books, one content
     * under two books, and copies of an older version. Nothing of the person's is ever deleted.
     */
    suspend fun settle(root: String) {
        // Only a file whose content is known can be told to be the same book as another.
        fill.identify(root)
        dropRemoved(root)
        uniteSameContent()
        askForNewVersions()
        fill.describe()
    }

    /** The files of books that were removed: they move to a book with that content, or go when the app made them. */
    private suspend fun dropRemoved(root: String) {
        val rows = rows() ?: return
        val catalog = CatalogRows(rows)
        val live = rows.books.filter { !it.deleted }
        val taken = rows.files.map { it.bookUid to it.format }.toMutableSet()
        val gone = rows.books.filter { it.deleted }.associateBy { it.uid }
        for (file in rows.files.filter { it.bookUid in gone }) {
            val book = gone.getValue(file.bookUid)
            val twin = live.firstOrNull { other ->
                (other.uid to file.format) !in taken && file.hash != null &&
                    catalog.format(other.uid, file.format)?.contentHash == file.hash
            }
            val saved = session.changing {
                removeFile(book.uid, file.format)
                twin?.let { saveFile(file.copy(bookUid = it.uid)) }
                saveWish(book.uid, null)
            }
            if (saved is Result.Fail) continue
            if (twin != null) taken += twin.uid to file.format else deleteIfApps(root, pathOf(book, file), file)
        }
        rows.wishes.filter { it in gone }.forEach { uid -> session.changing { saveWish(uid, null) } }
    }

    /**
     * Two books with one content, each on its own devices, become one: the device that has the files of the one with
     * the greater identifier gives them to the other and removes its own, with the later reading kept. Only that
     * device acts, so two devices never remove each other's.
     */
    private suspend fun uniteSameContent() {
        var rows = rows() ?: return
        for ((uid, entries) in rows.held().groupBy { it.book.uid }) {
            val other = twinOf(rows, uid, entries) ?: continue
            unite(rows, entries.first().book, other)
            rows = rows() ?: return
        }
    }

    /** The book with a smaller identifier, on other devices only, that holds a content of the files of [uid]. */
    private fun twinOf(rows: AcervoRows, uid: String, entries: List<Held>): BookRow? {
        val catalog = CatalogRows(rows)
        val contents = entries.filter { it.file.hash != null && it.format?.contentHash == it.file.hash }
            .map { it.file.format to it.file.hash }.toSet()
        val holders = rows.holdersOf(uid)
        return rows.books.firstOrNull { book ->
            !book.deleted && book.uid < uid && catalog.files(book.uid).isEmpty() &&
                rows.holdersOf(book.uid).none { it in holders } &&
                catalog.liveFormats(book.uid).any { (it.format to it.contentHash) in contents }
        }
    }

    private fun AcervoRows.holdersOf(uid: String): Set<String> =
        copies.filter { it.bookUid == uid && !it.deleted }.map { it.device }.toSet()

    private suspend fun unite(rows: AcervoRows, mine: BookRow, other: BookRow) {
        val state = rows.states.firstOrNull { it.bookUid == mine.uid }
        val theirs = rows.states.firstOrNull { it.bookUid == other.uid }
        val later = state?.openedAt != null && state.openedAt > theirs?.openedAt.orEmpty()
        session.changing { now ->
            moveFiles(rows, mine.uid, other.uid)
            if (later) saveState(BookStateRow(other.uid, state.page, state.zoom, state.continuous, state.openedAt))
            movePositions(rows, mine.uid, other.uid, later)
            if (rows.read[mine.uid] == true && other.uid !in rows.read) saveRead(other.uid, true)
            if (other.customTitle == null) mine.customTitle?.let { renameBook(other.uid, it) }
            if (!other.hidden && mine.hidden) hideBook(other.uid, true)
            deleteBook(mine.uid, now)
        }
    }

    /** Gives the files of [from], and the formats [to] lacks, to [to]. */
    private fun AcervoWriter.moveFiles(rows: AcervoRows, from: String, to: String) {
        val catalog = CatalogRows(rows)
        val files = catalog.files(from)
        removeFile(from)
        files.forEach { saveFile(it.copy(bookUid = to)) }
        val there = catalog.liveFormats(to).map { it.format }
        catalog.liveFormats(from).filter { it.format !in there }.forEach { saveFormat(it.copy(bookUid = to)) }
    }

    /** The places in the flowing formats go too: the ones [to] lacks, and every one when [from] was read [later]. */
    private fun AcervoWriter.movePositions(rows: AcervoRows, from: String, to: String, later: Boolean) {
        val there = rows.positions.filter { it.bookUid == to }.map { it.format }
        rows.positions.filter { it.bookUid == from && (later || it.format !in there) }
            .forEach { savePosition(it.copy(bookUid = to)) }
    }

    /** A copy the app made of a version the book no longer is gets asked again. */
    private suspend fun askForNewVersions() {
        val rows = rows() ?: return
        val old = rows.held().filter { it.file.managed && it.isOtherVersion() && it.book.uid !in rows.wishes }
        old.forEach { entry -> session.changing { now -> saveWish(entry.book.uid, now, entry.file.format) } }
    }

    /** The books asked for that are not here as the book is now, and whose content and size are known. */
    suspend fun wanted(): List<WantedBook> {
        val rows = rows() ?: return emptyList()
        val catalog = CatalogRows(rows)
        return rows.books.filter { !it.deleted && it.uid in rows.wishes }.mapNotNull { book ->
            val opening = rows.wishedFormats[book.uid]
                ?: BookFormats.opening(catalog.liveFormats(book.uid).map { it.format })
            val format = opening?.let { catalog.format(book.uid, it) }
            val hash = format?.contentHash
            val size = format?.size
            val here = catalog.present(book.uid).any { it.format == opening && it.hash == hash }
            if (hash == null || size == null || here) {
                null
            } else {
                WantedBook(book.uid, shownTitle(book), hash, size, format.fileName)
            }
        }
    }

    /** The file of this device with the content [hash], when it is known to be still that. */
    suspend fun served(root: String, hash: String): ServedBook? {
        val held = rows()?.held().orEmpty().filter { it.file.hash == hash }
        return held.firstOrNull { untouched(root, it.path, it.file) }?.let { ServedBook(it.path) }
    }

    /** The picture of the cover with the content [hash]. */
    suspend fun cover(hash: String): ByteArray? {
        val rows = rows() ?: return null
        val book = rows.books.firstOrNull { !it.deleted && it.coverHash == hash } ?: return null
        val local = rows.files.firstOrNull { it.bookUid == book.uid && it.coverName != null }?.coverName
        val bytes = local?.let { files.readCover(it) } ?: coverOfOthers(book)?.let { files.readCover(it) }
        return bytes?.takeIf { files.digest(it) == hash }
    }

    suspend fun missingCovers(): List<MissingCover> {
        val rows = rows() ?: return emptyList()
        val drawn = rows.files.filter { it.coverName != null }.map { it.bookUid }.toSet()
        return rows.books.filter { !it.deleted && it.uid !in drawn }.mapNotNull { book ->
            val name = coverOfOthers(book)
            val hash = book.coverHash
            if (name == null || hash == null || files.hasCover(name)) null else MissingCover(book.uid, hash, name)
        }
    }

    /** Keeps a cover that arrived, when it is the picture it says it is. */
    suspend fun storeCover(cover: MissingCover, bytes: ByteArray) {
        if (files.digest(bytes) == cover.hash) files.saveCover(cover.name, bytes)
    }
}
