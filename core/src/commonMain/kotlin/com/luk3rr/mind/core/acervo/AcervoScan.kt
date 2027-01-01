/*
 * Filename: acervo/AcervoScan.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.AcervoWriter
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookFormatRow
import com.luk3rr.mind.core.store.BookRow

/** The changes of a scan to the catalog, to be written in one transaction, and what the person is told about them. */
internal class ScanPlan(
    val actions: List<AcervoWriter.(now: String) -> Unit>,
    val added: List<String>,
    val changed: List<String>,
    val moved: List<String>,
    val missing: List<String>,
)

private class Known(val book: BookRow, val file: BookFileRow) {
    val path get() = pathOf(book, file)
}

private fun fileRow(uid: String, found: FoundFile, status: String, previous: BookFileRow?, now: String) = BookFileRow(
    bookUid = uid,
    size = found.size,
    modifiedMs = found.modifiedMs,
    status = status,
    pages = previous?.pages,
    coverName = previous?.coverName,
    titleSource = previous?.titleSource ?: TitleSource.FILE,
    seenAt = now,
    relPath = found.relPath,
    hash = previous?.hash,
    managed = previous?.managed == true,
    format = formatOf(found.relPath),
)

private fun formatRow(uid: String, found: FoundFile) = BookFormatRow(
    uid,
    formatOf(found.relPath),
    found.size,
    null,
    found.relPath.substringAfterLast('/'),
)

/**
 * The book a file belongs to, by where it is: every file of a folder with a `metadata.opf` is of one book, and
 * elsewhere the files of one folder that have the same name without the extension are.
 */
private fun groupOf(relPath: String, bookFolders: Set<String>): String {
    val folder = relPath.substringBeforeLast('/', "")
    return if (folder in bookFolders) "folder:$folder" else "file:$folder/${fileStem(relPath)}"
}

/** The actions and the books a scan touched, collected while it compares, with the books of each group of files. */
private class Collector(val bookFolders: Set<String>) {
    val actions = mutableListOf<AcervoWriter.(String) -> Unit>()
    val added = mutableListOf<String>()
    val changed = linkedSetOf<String>()
    val moved = linkedSetOf<String>()
    val missing = linkedSetOf<String>()

    /** The books with a file in each group. */
    val owners = mutableMapOf<String, MutableSet<String>>()

    /** The formats each book has a file of on this device once the scan is done. */
    val held = mutableMapOf<String, MutableSet<String>>()

    fun own(uid: String, relPath: String) {
        owners.getOrPut(groupOf(relPath, bookFolders)) { linkedSetOf() } += uid
    }

    fun hold(uid: String, relPath: String) {
        held.getOrPut(uid) { mutableSetOf() } += formatOf(relPath)
        own(uid, relPath)
    }
}

/**
 * Compares what a folder holds with the books that have a file on this device (the others of the catalog are on other
 * devices, and a new file with the content of one of them becomes its file), reading nothing from the books it knows:
 * a file with the size and date it had is the same file; one with others was edited (it keeps its identity and its
 * progress, and its name, cover and page count are made again); one that is gone and has a twin of the same content
 * elsewhere was moved. A new file that is a format its book lacks joins that book; a format that is gone while the
 * book keeps another file leaves it, and a book whose files are all gone stays in the catalog as missing. A file is
 * only read to tell a move, and only when its size is that of a file that went missing and its hash is known
 * (otherwise size and date must agree).
 */
internal class AcervoScan(private val files: BookFiles, private val ids: IdSource) {
    suspend fun plan(root: String, rows: AcervoRows, listing: Listing): ScanPlan {
        val catalog = CatalogRows(rows)
        val live = rows.books.filter { !it.deleted }.associateBy { it.uid }
        val known = rows.files.mapNotNull { file -> live[file.bookUid]?.let { Known(it, file) } }
        val present = listing.files.associateBy { it.relPath }
        val byPath = known.associateBy { it.path }
        val out = Collector(listing.bookFolders)
        known.forEach { out.own(it.book.uid, it.path) }
        samePaths(catalog, present, byPath, out)
        val lost = known.filter { it.path !in present }.toMutableList()
        val unmatched = findMoves(root, listing.files.filter { it.relPath !in byPath }, lost, out)
        addNew(catalog, attach(root, unmatched, live.values.toList(), catalog, out), out)
        gone(catalog, lost, out)
        return ScanPlan(out.actions, out.added, out.changed.toList(), out.moved.toList(), out.missing.toList())
    }

    /** The files whose path is still there: untouched, brought back from missing, or edited. */
    private fun samePaths(
        catalog: CatalogRows,
        present: Map<String, FoundFile>,
        byPath: Map<String, Known>,
        out: Collector,
    ) {
        for ((path, found) in present) {
            val match = byPath[path] ?: continue
            val file = match.file
            val uid = match.book.uid
            out.hold(uid, path)
            when {
                file.size != found.size || file.modifiedMs != found.modifiedMs -> {
                    out.changed += uid
                    // What the book says of itself comes from its PDF, else from its only file.
                    val describes = file.format == BookFormats.PDF || catalog.formatNames(match.book).size == 1
                    out.actions += { now ->
                        if (describes) describeBook(uid, null, null, null, null)
                        // A file that was edited is the person's: the app does not delete it any more.
                        val edited = fileRow(uid, found, BookStatus.NEW, file, now)
                        saveFile(edited.copy(hash = null, managed = false))
                        saveFormat(formatRow(uid, found))
                    }
                }

                file.status == BookStatus.MISSING -> out.actions += { now ->
                    saveFile(fileRow(uid, found, BookStatus.OK, file, now))
                }
            }
        }
    }

    /** Pairs the new paths with the files that are gone; takes the paired ones out of [lost] and returns the rest. */
    private suspend fun findMoves(
        root: String,
        candidates: List<FoundFile>,
        lost: MutableList<Known>,
        out: Collector,
    ): List<FoundFile> {
        val unmatched = mutableListOf<FoundFile>()
        for (found in candidates) {
            val twin = lost.firstOrNull { twinOf(it, found, root) }
            if (twin == null) {
                unmatched += found
            } else {
                lost.remove(twin)
                val uid = twin.book.uid
                out.moved += uid
                out.hold(uid, found.relPath)
                out.actions += { now -> saveFile(fileRow(uid, found, BookStatus.OK, twin.file, now)) }
            }
        }
        return unmatched
    }

    /**
     * Gives the new files that hold a format of a book whose file is not here to that book; the rest are returned. A
     * file is only read when its size is that of such a format.
     */
    private suspend fun attach(
        root: String,
        found: List<FoundFile>,
        books: List<BookRow>,
        catalog: CatalogRows,
        out: Collector,
    ): List<FoundFile> {
        val awaited = books.flatMap { book ->
            val here = catalog.files(book.uid).map { it.format }
            catalog.liveFormats(book.uid).filter { it.format !in here && it.contentHash != null }
        }.toMutableList()
        return found.filter { file ->
            val format = formatOf(file.relPath)
            val sized = awaited.filter { it.format == format && it.size == file.size }
            val hash = if (sized.isEmpty()) null else files.hash(root, file.relPath)
            val match = sized.firstOrNull { it.contentHash == hash }
            if (match != null) {
                awaited.remove(match)
                out.hold(match.bookUid, file.relPath)
                out.actions += { now ->
                    saveFile(fileRow(match.bookUid, file, BookStatus.NEW, null, now).copy(hash = hash))
                }
            }
            match == null
        }
    }

    /** The files that are of no book yet: each joins the book of its group that lacks its format, or makes one. */
    private fun addNew(catalog: CatalogRows, found: List<FoundFile>, out: Collector) {
        val books = linkedMapOf<String, MutableList<FoundFile>>()
        val joined = mutableListOf<Pair<String, FoundFile>>()
        val order = compareBy<FoundFile> { BookFormats.ALL.indexOf(formatOf(it.relPath)) }.thenBy { it.relPath }
        for (file in found.sortedWith(order)) {
            val group = groupOf(file.relPath, out.bookFolders)
            val format = formatOf(file.relPath)
            val uid = out.owners[group]?.firstOrNull { format !in out.held[it].orEmpty() }
                ?: ids.newId().also { books[it] = mutableListOf() }
            out.hold(uid, file.relPath)
            books[uid]?.add(file) ?: joined.add(uid to file)
        }
        books.forEach { (uid, files) -> create(uid, files, out) }
        for ((uid, file) in joined) {
            val format = formatOf(file.relPath)
            // A format another device has keeps what it says: this file may be another version of it.
            val elsewhere = catalog.format(uid, format)?.takeIf { it.deletedAt == null } != null
            out.changed += uid
            out.actions += { now ->
                saveFile(fileRow(uid, file, BookStatus.NEW, null, now))
                if (!elsewhere) saveFormat(formatRow(uid, file))
            }
        }
    }

    private fun create(uid: String, found: List<FoundFile>, out: Collector) {
        val first = found.first()
        val opening = checkNotNull(BookFormats.opening(found.map { formatOf(it.relPath) }))
        out.added += uid
        out.actions += { now ->
            insertBook(BookRow(uid, first.relPath, opening, fileTitle(first.relPath), null, now, deleted = false))
            found.forEach { file ->
                saveFile(fileRow(uid, file, BookStatus.NEW, null, now))
                saveFormat(formatRow(uid, file))
            }
        }
    }

    /** The files that are gone: a format leaves a book that keeps another file, else the book is missing. */
    private fun gone(catalog: CatalogRows, lost: List<Known>, out: Collector) {
        val device = catalog.rows.device
        for (entry in lost) {
            val uid = entry.book.uid
            val format = entry.file.format
            val kept = out.held[uid].orEmpty()
            if (kept.isEmpty()) {
                if (entry.file.status != BookStatus.MISSING) {
                    out.missing += uid
                    out.actions += { now -> saveFile(entry.file.copy(status = BookStatus.MISSING, seenAt = now)) }
                }
            } else {
                out.changed += uid
                // The same format under another name has already taken the place of this file.
                if (format in kept) continue
                val elsewhere = catalog.rows.copies.any {
                    it.bookUid == uid && it.format == format && !it.deleted && it.device != device
                }
                val row = catalog.format(uid, format)
                out.actions += { now ->
                    removeFile(uid, format)
                    if (!elsewhere && row != null) saveFormat(row.copy(deletedAt = now))
                }
            }
        }
    }

    /** Whether [found] is the file of [lost] under another path. */
    private suspend fun twinOf(lost: Known, found: FoundFile, root: String): Boolean {
        val file = lost.file
        if (file.size != found.size || file.format != formatOf(found.relPath)) return false
        val hash = file.hash ?: return file.modifiedMs == found.modifiedMs
        return files.hash(root, found.relPath) == hash
    }
}
