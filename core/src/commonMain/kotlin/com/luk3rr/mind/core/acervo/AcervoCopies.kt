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
import com.luk3rr.mind.core.store.BookCopyRow
import com.luk3rr.mind.core.store.BookFileRow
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

    /** Takes a book out of the catalog; the file goes with it only when the app made it and it did not change. */
    suspend fun removeFromCatalog(root: String?, uid: String): Result<EmptyOutput> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        val rows = read.data.first
        val book = rows.books.firstOrNull { it.uid == uid && !it.deleted }
            ?: return fail(ErrorCode.VALIDATION_ERROR, NOT_FOUND)
        val file = rows.files.firstOrNull { it.bookUid == uid }
        val removed = session.changing { now ->
            deleteBook(uid, now)
            saveWish(uid, null)
        }
        if (removed is Result.Fail) return removed
        file?.coverName?.let { files.deleteCover(it) }
        if (root != null && file != null) deleteIfApps(root, pathOf(book, file), file)
        return Result.Ok(EmptyOutput())
    }

    /** Asks for the file of a book; it is kept until it arrives or the person cancels. */
    suspend fun wish(uid: String, root: String?): Result<EmptyOutput> {
        if (root == null) return fail(ErrorCode.VALIDATION_ERROR, NO_FOLDER)
        val saved = session.changing { now -> saveWish(uid, now) }
        return if (saved is Result.Fail) saved else Result.Ok(EmptyOutput())
    }

    suspend fun cancel(uid: String): Result<EmptyOutput> {
        val saved = session.changing { saveWish(uid, null) }
        return if (saved is Result.Fail) saved else Result.Ok(EmptyOutput())
    }

    /** Deletes the copy the app keeps on this device; the book stays in the catalog, with where the person was. */
    suspend fun removeCopy(root: String?, uid: String): Result<EmptyOutput> {
        val read = session.read()
        if (read !is Result.Ok) return read as Result.Fail
        if (!read.data.second) return fail(ErrorCode.VALIDATION_ERROR, NOT_WRITABLE)
        val rows = read.data.first
        val book = rows.books.firstOrNull { it.uid == uid && !it.deleted }
            ?: return fail(ErrorCode.VALIDATION_ERROR, NOT_FOUND)
        val file = rows.files.firstOrNull { it.bookUid == uid }?.takeIf { it.managed }
        if (root == null || file == null) return fail(ErrorCode.VALIDATION_ERROR, NOT_MANAGED)
        if (!untouched(root, pathOf(book, file), file)) return fail(ErrorCode.VALIDATION_ERROR, CHANGED)
        keepCover(book, file)
        files.delete(root, pathOf(book, file))
        val saved = session.changing { now ->
            removeFile(uid)
            saveCopy(BookCopyRow(uid, device(), fill.deviceName, now, deleted = true))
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
            val same = rows.books.firstOrNull { !it.deleted && it.contentHash == hash }
            val uid = same?.uid ?: ids.newId()
            duplicate = same != null && rows.held().any { it.book.uid == same.uid }
            added = AddedBook(uid, known = same != null)
            if (!duplicate) {
                if (same == null) {
                    val shown = title?.trim()?.takeIf { it.isNotEmpty() } ?: fileTitle(name)
                    insertBook(BookRow(uid, name, "pdf", shown, hash, now, deleted = false, size = found.size))
                }
                saveFile(arrived(uid, found, hash, now))
                saveWish(uid, null)
            }
        }
        if (saved is Result.Fail || duplicate) files.delete(root, found.relPath)
        if (saved is Result.Fail) return saved
        fill.readNewBooks(root)
        fill.describe()
        return Result.Ok(checkNotNull(added))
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
    )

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
        val before = rows()?.held()?.firstOrNull { it.book.uid == uid }
        val saved = session.changing { now ->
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
        val live = rows.books.filter { !it.deleted }
        val taken = rows.files.map { it.bookUid }.toMutableSet()
        val gone = rows.books.filter { it.deleted }.associateBy { it.uid }
        for (file in rows.files.filter { it.bookUid in gone }) {
            val book = gone.getValue(file.bookUid)
            val twin = live.firstOrNull { it.uid !in taken && file.hash != null && it.contentHash == file.hash }
            val saved = session.changing {
                removeFile(book.uid)
                twin?.let { saveFile(file.copy(bookUid = it.uid)) }
                saveWish(book.uid, null)
            }
            if (saved is Result.Fail) continue
            if (twin != null) taken += twin.uid else deleteIfApps(root, pathOf(book, file), file)
        }
        rows.wishes.filter { it in gone }.forEach { uid -> session.changing { saveWish(uid, null) } }
    }

    /**
     * Two books with one content, each on its own devices, become one: the device that has the file of the one with
     * the greater identifier gives it to the other and removes its own, with the later reading kept. Only that device
     * acts, so two devices never remove each other's.
     */
    private suspend fun uniteSameContent() {
        val rows = rows() ?: return
        val live = rows.books.filter { !it.deleted }
        for (mine in rows.held()) {
            val hash = mine.book.contentHash ?: continue
            val holders = rows.holdersOf(mine.book.uid)
            val other = live.firstOrNull { book ->
                book.uid < mine.book.uid && book.contentHash == hash &&
                    rows.files.none { it.bookUid == book.uid } && rows.holdersOf(book.uid).none { it in holders }
            }
            if (mine.file.hash == hash && other != null) unite(rows, mine, other)
        }
    }

    private fun AcervoRows.holdersOf(uid: String): Set<String> =
        copies.filter { it.bookUid == uid && !it.deleted }.map { it.device }.toSet()

    private suspend fun unite(rows: AcervoRows, mine: Held, other: BookRow) {
        val state = rows.states.firstOrNull { it.bookUid == mine.book.uid }
        val theirs = rows.states.firstOrNull { it.bookUid == other.uid }
        val later = state?.openedAt != null && state.openedAt > theirs?.openedAt.orEmpty()
        session.changing { now ->
            removeFile(mine.book.uid)
            saveFile(mine.file.copy(bookUid = other.uid))
            if (later) saveState(BookStateRow(other.uid, state.page, state.zoom, state.continuous, state.openedAt))
            if (rows.read[mine.book.uid] == true && other.uid !in rows.read) saveRead(other.uid, true)
            if (other.customTitle == null) mine.book.customTitle?.let { renameBook(other.uid, it) }
            if (!other.hidden && mine.book.hidden) hideBook(other.uid, true)
            deleteBook(mine.book.uid, now)
        }
    }

    /** A copy the app made of a version the book no longer is gets asked again. */
    private suspend fun askForNewVersions() {
        val rows = rows() ?: return
        val old = rows.held().filter { it.file.managed && it.isOtherVersion() && it.book.uid !in rows.wishes }
        old.forEach { entry -> session.changing { now -> saveWish(entry.book.uid, now) } }
    }

    /** The books asked for that are not here as the book is now, and whose content and size are known. */
    suspend fun wanted(): List<WantedBook> {
        val rows = rows() ?: return emptyList()
        val held = rows.held().associateBy { it.book.uid }
        return rows.books.filter { !it.deleted && it.uid in rows.wishes }.mapNotNull { book ->
            val hash = book.contentHash
            val size = book.size
            if (hash == null || size == null || held[book.uid]?.file?.hash == hash) {
                null
            } else {
                WantedBook(book.uid, shownTitle(book), hash, size, book.relPath.substringAfterLast('/'))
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
        val local = rows.files.firstOrNull { it.bookUid == book.uid }?.coverName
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
