/*
 * Filename: AcervoApi.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.acervo.AcervoService
import com.luk3rr.mind.core.acervo.AddedBook
import com.luk3rr.mind.core.acervo.BookArrangement
import com.luk3rr.mind.core.acervo.BookDetails
import com.luk3rr.mind.core.acervo.BookReader
import com.luk3rr.mind.core.acervo.BookReaderInfo
import com.luk3rr.mind.core.acervo.CatalogView
import com.luk3rr.mind.core.acervo.OpenedBook
import com.luk3rr.mind.core.acervo.ScanProgress
import com.luk3rr.mind.core.acervo.ScanReport
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.core.contract.ReaderLocation
import com.luk3rr.mind.core.contract.ReaderOutline
import com.luk3rr.mind.core.contract.ReaderSearch
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.reader.ReflowSpec
import com.luk3rr.mind.core.sync.ByteSink

/** The reader of the books of the catalog; every call names the folder and the book. */
interface BookReaderApi {
    /** Opens a book: its pages, and where and how the person left it. */
    suspend fun info(root: String, uid: String): Result<BookReaderInfo> = unavailable()

    /** Makes a book open with [format], or with the usual one for `null`, from the next [info] on. */
    fun openWith(uid: String, format: String?) = Unit

    /**
     * Lays a flowing book out as [spec] asks and answers its pages and the one that shows the place the person is at:
     * that of the page [from] of the layout until now, or the remembered one when there was none.
     */
    suspend fun arrange(root: String, uid: String, spec: ReflowSpec, from: Int? = null): Result<BookArrangement> =
        unavailable()

    /** Remembers the page the person is on, and how they read. */
    suspend fun savePosition(
        root: String,
        uid: String,
        page: Int,
        zoom: Double?,
        continuous: Boolean?,
    ): Result<EmptyOutput> = unavailable()

    suspend fun outline(root: String, uid: String): Result<ReaderOutline> = unavailable()

    suspend fun page(root: String, uid: String, number: Int, scale: Double): Result<PageImage> = unavailable()

    /** The lines of a page with the place of each character; a page that is a picture is read first. */
    suspend fun layout(root: String, uid: String, number: Int): Result<PageLayout> = unavailable()

    suspend fun search(root: String, uid: String, query: String): Result<ReaderSearch> = unavailable()

    suspend fun locate(root: String, uid: String, number: Int, quote: String): Result<ReaderLocation> = unavailable()

    /** Lets go of the file of a book whose reader was closed. */
    suspend fun release(root: String, uid: String): Result<EmptyOutput> = unavailable()
}

/**
 * The catalog of books of a folder the person chose (the Acervo), above the workspaces. The folder is given with each
 * call, because it belongs to the device, not to the catalog.
 */
@Suppress("TooManyFunctions") // one function per thing the person can do with the catalog
interface AcervoApi {
    /** Whether this device can keep a catalog of books. */
    val available: Boolean get() = false

    /** The reader of the books. */
    val reader: BookReaderApi get() = NoBookReader

    /** The folder of the books of a device that does not let the person choose one; `null` where they choose. */
    val fixedFolder: String? get() = null

    /** Tells the folder of the books on this device, for what happens with no screen open (downloads, uploads). */
    fun useFolder(root: String?) = Unit

    /** The bytes free on the disk of the folder of the books; `null` while there is no folder. */
    suspend fun freeSpace(): Long? = null

    /** Adds a PDF of this device: [write] gives its bytes, which are copied to the folder of the books. */
    suspend fun add(name: String, write: suspend (ByteSink) -> Unit): Result<AddedBook> = unavailable()

    /** Asks for the file of a book of another device; kept until it arrives or [cancel]. */
    suspend fun ask(uid: String, format: String? = null): Result<EmptyOutput> = unavailable()

    suspend fun cancel(uid: String): Result<EmptyOutput> = unavailable()

    /** Deletes the copy the app keeps on this device; the book stays in the catalog. */
    suspend fun removeCopy(uid: String, format: String? = null): Result<EmptyOutput> = unavailable()

    /** The books of the catalog, whether it may be changed and whether [root] can be reached; never scans. */
    suspend fun load(root: String?): Result<CatalogView> = unavailable()

    /** Looks at the folder again, only when asked; see [ScanReport]. Cancelling it keeps what was already done. */
    suspend fun scan(root: String, onProgress: (ScanProgress) -> Unit = {}): Result<ScanReport> = unavailable()

    /** The picture of the cover of a book: `png` or `jpg` bytes, or `null` while it is not made. */
    suspend fun cover(uid: String): Result<ByteArray?> = unavailable()

    suspend fun details(uid: String): Result<BookDetails> = unavailable()

    /** Takes a book out of the catalog and forgets where the person was in it; the file is never touched. */
    suspend fun remove(uid: String): Result<EmptyOutput> = unavailable()

    /** Gives a book the name the person chose, kept by every scan; `null` goes back to the name of its files. */
    suspend fun rename(uid: String, title: String?): Result<EmptyOutput> = unavailable()

    /** Keeps a book out of the catalog unless the hidden ones are asked for, or brings it back. */
    suspend fun setHidden(uid: String, hidden: Boolean): Result<EmptyOutput> = unavailable()

    /** Takes the person back to the first page of a book, with the way of reading it had at the start. */
    suspend fun resetProgress(uid: String): Result<EmptyOutput> = unavailable()

    /** Marks a book as read, or as not read. */
    suspend fun setRead(uid: String, read: Boolean): Result<EmptyOutput> = unavailable()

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

internal object NoBookReader : BookReaderApi

internal class BookReaderApiImpl(private val reader: BookReader) : BookReaderApi {
    override suspend fun info(root: String, uid: String) = reader.info(root, uid)

    override fun openWith(uid: String, format: String?) = reader.openWith(uid, format)

    override suspend fun arrange(root: String, uid: String, spec: ReflowSpec, from: Int?) =
        reader.arrange(root, uid, spec, from)

    override suspend fun savePosition(root: String, uid: String, page: Int, zoom: Double?, continuous: Boolean?) =
        reader.savePosition(root, uid, page, zoom, continuous)

    override suspend fun outline(root: String, uid: String) = reader.outline(root, uid)

    override suspend fun page(root: String, uid: String, number: Int, scale: Double) =
        reader.page(root, uid, number, scale)

    override suspend fun layout(root: String, uid: String, number: Int) = reader.layout(root, uid, number)

    override suspend fun search(root: String, uid: String, query: String) = reader.search(root, uid, query)

    override suspend fun locate(root: String, uid: String, number: Int, quote: String) =
        reader.locate(root, uid, number, quote)

    override suspend fun release(root: String, uid: String) = reader.release(root, uid)
}

@Suppress("TooManyFunctions") // one function per function of the interface
internal class AcervoApiImpl(
    private val service: AcervoService,
    override val reader: BookReaderApi,
    private val fixed: String?,
) : AcervoApi {
    override val available: Boolean get() = true

    override val fixedFolder: String? get() = fixed

    override fun useFolder(root: String?) {
        service.folder = fixed ?: root
    }

    override suspend fun freeSpace() = service.freeSpace()

    override suspend fun add(name: String, write: suspend (ByteSink) -> Unit) =
        service.copies.add(service.folder, name, write)

    override suspend fun ask(uid: String, format: String?) = service.copies.wish(uid, service.folder, format)

    override suspend fun cancel(uid: String) = service.copies.cancel(uid)

    override suspend fun removeCopy(uid: String, format: String?) =
        service.copies.removeCopy(service.folder, uid, format)

    override suspend fun load(root: String?) = service.load(root)

    override suspend fun scan(root: String, onProgress: (ScanProgress) -> Unit) = service.scan(root, onProgress)

    override suspend fun cover(uid: String) = service.cover(uid)

    override suspend fun details(uid: String) = service.details(uid)

    override suspend fun remove(uid: String) = service.remove(uid)

    override suspend fun resetProgress(uid: String) = service.resetProgress(uid)

    override suspend fun rename(uid: String, title: String?) = service.rename(uid, title)

    override suspend fun setHidden(uid: String, hidden: Boolean) = service.setHidden(uid, hidden)

    override suspend fun setRead(uid: String, read: Boolean) = service.setRead(uid, read)

    override suspend fun open(root: String, uid: String) = service.open(root, uid)

    override suspend fun saveState(uid: String, page: Int, zoom: Double?, continuous: Boolean?) =
        service.saveState(uid, page, zoom, continuous)
}
