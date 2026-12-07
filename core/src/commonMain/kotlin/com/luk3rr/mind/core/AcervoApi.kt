/*
 * Filename: AcervoApi.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.acervo.AcervoService
import com.luk3rr.mind.core.acervo.BookDetails
import com.luk3rr.mind.core.acervo.CatalogView
import com.luk3rr.mind.core.acervo.OpenedBook
import com.luk3rr.mind.core.acervo.ScanProgress
import com.luk3rr.mind.core.acervo.ScanReport
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail

/**
 * The catalog of books of a folder the person chose (the Acervo), above the workspaces. The folder is given with each
 * call, because it belongs to the device, not to the catalog.
 */
interface AcervoApi {
    /** Whether this device can keep a catalog of books. */
    val available: Boolean get() = false

    /** The books of the catalog, whether it may be changed and whether [root] can be reached; never scans. */
    suspend fun load(root: String?): Result<CatalogView> = unavailable()

    /** Looks at the folder again, only when asked; see [ScanReport]. Cancelling it keeps what was already done. */
    suspend fun scan(root: String, onProgress: (ScanProgress) -> Unit = {}): Result<ScanReport> = unavailable()

    /** The picture of the cover of a book: `png` or `jpg` bytes, or `null` while it is not made. */
    suspend fun cover(uid: String): Result<ByteArray?> = unavailable()

    suspend fun details(uid: String): Result<BookDetails> = unavailable()

    /** Takes a book out of the catalog and forgets where the person was in it; the file is never touched. */
    suspend fun remove(uid: String): Result<EmptyOutput> = unavailable()

    /** Takes the person back to the first page of a book, with the way of reading it had at the start. */
    suspend fun resetProgress(uid: String): Result<EmptyOutput> = unavailable()

    /** Gets a book ready for the reader: its file and where the person was. */
    suspend fun open(root: String, uid: String): Result<OpenedBook> = unavailable()

    /** Remembers where the person is in a book. */
    suspend fun saveState(uid: String, page: Int, zoom: Double?, continuous: Boolean?): Result<EmptyOutput> =
        unavailable()
}

private fun <T> unavailable(): Result<T> =
    fail(ErrorCode.UNSUPPORTED_FILE, "O acervo não está disponível neste aparelho.")

/** For cores without a catalog of books. */
internal object NoAcervo : AcervoApi

internal class AcervoApiImpl(private val service: AcervoService) : AcervoApi {
    override val available: Boolean get() = true

    override suspend fun load(root: String?) = service.load(root)

    override suspend fun scan(root: String, onProgress: (ScanProgress) -> Unit) = service.scan(root, onProgress)

    override suspend fun cover(uid: String) = service.cover(uid)

    override suspend fun details(uid: String) = service.details(uid)

    override suspend fun remove(uid: String) = service.remove(uid)

    override suspend fun resetProgress(uid: String) = service.resetProgress(uid)

    override suspend fun open(root: String, uid: String) = service.open(root, uid)

    override suspend fun saveState(uid: String, page: Int, zoom: Double?, continuous: Boolean?) =
        service.saveState(uid, page, zoom, continuous)
}
