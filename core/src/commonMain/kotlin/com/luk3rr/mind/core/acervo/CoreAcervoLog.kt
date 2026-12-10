/*
 * Filename: acervo/CoreAcervoLog.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.sync.AcervoLog
import com.luk3rr.mind.core.sync.BookDownload
import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.FileTarget
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** The catalog of the core as synchronization sees it, with the folder of books of this device. */
internal class CoreAcervoLog(
    private val session: AcervoSession,
    private val service: AcervoService,
    private val files: BookFiles,
    override val revision: String,
) : AcervoLog {
    private val copies = service.copies

    override suspend fun exists() = session.exists()

    override suspend fun <T> exchanging(block: (ChangeLog) -> T) = session.exchanging(block)

    override fun named(deviceName: String) {
        service.deviceName = deviceName
    }

    /** The folder of books, when it is chosen and can be read: a disk that is not there is not written to. */
    private suspend fun root(): String? = service.folder?.takeIf { files.accessible(it) }

    private suspend fun writableRows() = (session.read() as? Result.Ok)?.data?.takeIf { it.second }?.first

    override suspend fun settle(): Boolean {
        val root = root() ?: return false
        val before = writableRows() ?: return false
        copies.settle(root)
        return writableRows() != before
    }

    override suspend fun missingCovers() = copies.missingCovers()

    override suspend fun storeCover(cover: MissingCover, bytes: ByteArray) = copies.storeCover(cover, bytes)

    override suspend fun downloads(): List<BookDownload>? {
        val root = root() ?: return null
        if (writableRows() == null) return null
        val wanted = copies.wanted()
        val hashes = wanted.map { it.hash }.toSet()
        files.parts(root).filter { it !in hashes }.forEach { files.discardPart(root, it) }
        return wanted.map { BookDownload(it.uid, it.title, it.hash, it.size, BookTarget(root, it)) }
    }

    override suspend fun serve(hash: String, from: Long, sink: ByteSink) {
        val root = root()
        val book = root?.let { copies.served(it, hash) }
        if (root != null && book != null) return files.read(root, book.relPath, from, sink)
        val cover = copies.cover(hash)
            ?: throw SyncException(SyncErrorCode.FILE_MISSING, "The file is not here.")
        if (from < cover.size) sink.write(cover, from.toInt(), cover.size - from.toInt())
    }

    private inner class BookTarget(private val root: String, private val book: WantedBook) : FileTarget {
        override suspend fun partLength() = files.partLength(root, book.hash)

        override suspend fun append() = files.appendPart(root, book.hash)

        // Taking the file ends the wish, which takes this download out of the queue: it must not be cut in the middle.
        override suspend fun finish(): Boolean = withContext(NonCancellable) {
            val found = files.finishPart(root, book.hash, book.size, book.name)
            found?.let { copies.receive(root, book.uid, it, book.hash) }
            found != null
        }

        override suspend fun discard() = files.discardPart(root, book.hash)

        override suspend fun free() = files.free(root)
    }
}
