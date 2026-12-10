/*
 * Filename: AcervoSync.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.acervo.MissingCover
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The largest picture of a cover that is taken from another device. */
private const val MAX_COVER_BYTES = 5 * 1024 * 1024

/**
 * What the catalog of books needs beyond its rows: it settles the catalog, fetches the covers that are missing and
 * sets the queue of the books asked for. A request has no size limit: the person asked for the book.
 */
internal class AcervoSync(
    private val books: AcervoLog,
    private val transfers: FileTransfers,
    private val read: suspend (deviceId: String, hash: String, from: Long, sink: ByteSink) -> Unit,
    /** Told when the books of this device changed, for the screens to read them again. */
    private val changed: () -> Unit,
) {
    private val gate = Mutex()

    /** Compares the catalog with this device, with [peers] as the devices to fetch from, in order. */
    suspend fun reconcile(peers: List<OriginalPeer>) = gate.withLock {
        if (!books.exists()) return@withLock
        var touched = books.settle()
        if (fetchCovers(peers)) touched = true
        if (touched) changed()
        books.downloads()?.let { wanted -> transfers.put(ACERVO_FILES, wanted.map { job(it, peers) }) }
    }

    private suspend fun fetchCovers(peers: List<OriginalPeer>): Boolean {
        var missing = books.missingCovers()
        var fetched = false
        for (peer in peers) {
            if (missing.isEmpty()) break
            val left = mutableListOf<MissingCover>()
            var answers = true
            for (cover in missing) {
                val picture = if (answers) picture(peer, cover.hash) else null
                if (picture == null) {
                    left += cover
                } else if (picture.isEmpty()) {
                    left += cover
                    // The device cannot be reached: the other covers are not asked of it.
                    answers = false
                } else {
                    books.storeCover(cover, picture)
                    fetched = true
                }
            }
            missing = left
        }
        return fetched
    }

    /** The picture from [peer]: `null` when it does not have it, empty when it could not be asked. */
    private suspend fun picture(peer: OriginalPeer, hash: String): ByteArray? {
        val collected = Collected()
        return try {
            read(peer.deviceId, hash, 0, collected)
            collected.bytes()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: SyncException) {
            if (error.code == SyncErrorCode.FILE_MISSING) null else ByteArray(0)
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            ByteArray(0)
        }
    }

    private fun job(book: BookDownload, peers: List<OriginalPeer>) = FileJob(
        key = bookKey(book.uid),
        group = ACERVO_FILES,
        label = book.title,
        hash = book.hash,
        size = book.size,
        sources = peers.map { peer ->
            FileSource(peer.deviceId, peer.name) { from, sink -> read(peer.deviceId, book.hash, from, sink) }
        },
        target = told(book.target),
        place = ACERVO_NAME,
        unlimited = true,
    )

    private fun told(target: FileTarget) = object : FileTarget by target {
        override suspend fun finish() = target.finish().also { if (it) changed() }
    }

    private class Collected : ByteSink {
        private val pieces = mutableListOf<ByteArray>()
        private var size = 0

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            size += length
            check(size <= MAX_COVER_BYTES) { "The cover is too large." }
            pieces += bytes.copyOfRange(offset, offset + length)
        }

        fun bytes(): ByteArray {
            val all = ByteArray(size)
            var at = 0
            pieces.forEach { piece ->
                piece.copyInto(all, at)
                at += piece.size
            }
            return all
        }
    }
}

/** The key of the file of the book [uid] in the queue of files. */
fun bookKey(uid: String): String = "book/$uid"
