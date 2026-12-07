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
import com.luk3rr.mind.core.store.BookRow

/** The changes of a scan to the catalog, to be written in one transaction, and what the person is told about them. */
internal class ScanPlan(
    val actions: List<AcervoWriter.(now: String) -> Unit>,
    val added: List<String>,
    val changed: List<String>,
    val moved: List<String>,
    val missing: List<String>,
)

private class Known(val book: BookRow, val file: BookFileRow?)

private fun fileRow(uid: String, found: FoundFile, status: String, previous: BookFileRow?, now: String) = BookFileRow(
    bookUid = uid,
    size = found.size,
    modifiedMs = found.modifiedMs,
    status = status,
    pages = previous?.pages,
    coverName = previous?.coverName,
    titleSource = previous?.titleSource ?: TitleSource.FILE,
    seenAt = now,
)

/** The actions and the names of the books a scan touched, collected while it compares. */
private class Collector {
    val actions = mutableListOf<AcervoWriter.(String) -> Unit>()
    val added = mutableListOf<String>()
    val changed = mutableListOf<String>()
    val moved = mutableListOf<String>()
    val missing = mutableListOf<String>()
}

/**
 * Compares what a folder holds with the catalog, reading nothing from the books: a file with the size and date it had
 * is the same file; one with others was edited (it keeps its identity and its progress, and its name, cover and page
 * count are made again); one that is gone and has a twin of the same content elsewhere was moved; one that is gone
 * stays in the catalog as missing. A file is only read to tell a move, and only when its size is that of a book that
 * went missing and the hash of that book is known (otherwise size and date must agree).
 */
internal class AcervoScan(private val files: BookFiles, private val ids: IdSource) {
    suspend fun plan(root: String, rows: AcervoRows, listing: Listing): ScanPlan {
        val fileOf = rows.files.associateBy { it.bookUid }
        val known = rows.books.filter { !it.deleted }.map { Known(it, fileOf[it.uid]) }
        val present = listing.pdfs.associateBy { it.relPath }
        val byPath = known.associateBy { it.book.relPath }
        val out = Collector()
        samePaths(present, byPath, out)
        val lost = known.filter { it.book.relPath !in present }.toMutableList()
        val unmatched = findMoves(root, listing.pdfs.filter { it.relPath !in byPath }, lost, out)
        addNew(unmatched, out)
        markMissing(lost, out)
        return ScanPlan(out.actions, out.added, out.changed, out.moved, out.missing)
    }

    /** The books whose path is still there: untouched, brought back from missing, or edited. */
    private fun samePaths(present: Map<String, FoundFile>, byPath: Map<String, Known>, out: Collector) {
        for ((path, found) in present) {
            val match = byPath[path] ?: continue
            val file = match.file
            val row = match.book
            when {
                file == null || file.size != found.size || file.modifiedMs != found.modifiedMs -> {
                    out.changed += row.uid
                    out.actions += { now ->
                        updateBook(row.uid, row.relPath, row.title, null)
                        saveFile(fileRow(row.uid, found, BookStatus.NEW, file, now))
                    }
                }

                file.status == BookStatus.MISSING -> out.actions += { now ->
                    saveFile(fileRow(row.uid, found, BookStatus.OK, file, now))
                }
            }
        }
    }

    /** Pairs the new paths with the books that are gone; takes the paired ones out of [lost] and returns the rest. */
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
                out.moved += twin.book.uid
                val row = twin.book
                out.actions += { now ->
                    updateBook(row.uid, found.relPath, row.title, row.contentHash)
                    saveFile(fileRow(row.uid, found, BookStatus.OK, twin.file, now))
                }
            }
        }
        return unmatched
    }

    private fun addNew(found: List<FoundFile>, out: Collector) {
        for (file in found) {
            val uid = ids.newId()
            out.added += uid
            out.actions += { now ->
                insertBook(BookRow(uid, file.relPath, "pdf", fileTitle(file.relPath), null, now, deleted = false))
                saveFile(fileRow(uid, file, BookStatus.NEW, null, now))
            }
        }
    }

    private fun markMissing(lost: List<Known>, out: Collector) {
        for (book in lost.filter { it.file?.status != BookStatus.MISSING }) {
            out.missing += book.book.uid
            out.actions += { now ->
                val none = BookFileRow(book.book.uid, 0, 0, BookStatus.MISSING, null, null, TitleSource.FILE, now)
                saveFile((book.file ?: none).copy(status = BookStatus.MISSING, seenAt = now))
            }
        }
    }

    /** Whether [found] is the file of [lost] under another path. */
    private suspend fun twinOf(lost: Known, found: FoundFile, root: String): Boolean {
        val file = lost.file ?: return false
        if (file.size != found.size) return false
        val hash = lost.book.contentHash ?: return file.modifiedMs == found.modifiedMs
        return files.hash(root, found.relPath) == hash
    }
}
