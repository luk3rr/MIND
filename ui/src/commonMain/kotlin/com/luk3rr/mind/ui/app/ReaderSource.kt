/*
 * Filename: ReaderSource.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.acervo.BookArrangement
import com.luk3rr.mind.core.acervo.BookReaderInfo
import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.BookActivityInput
import com.luk3rr.mind.core.contract.DocumentTimeInput
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.core.contract.ReaderInfo
import com.luk3rr.mind.core.contract.ReaderLocateInput
import com.luk3rr.mind.core.contract.ReaderLocation
import com.luk3rr.mind.core.contract.ReaderOutline
import com.luk3rr.mind.core.contract.ReaderPageInput
import com.luk3rr.mind.core.contract.ReaderRenderInput
import com.luk3rr.mind.core.contract.ReaderSearch
import com.luk3rr.mind.core.contract.ReaderSearchInput
import com.luk3rr.mind.core.contract.ReaderTargetInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeLeaveInput
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.ink.InkDocument
import com.luk3rr.mind.core.ink.InkMark
import com.luk3rr.mind.core.reader.ReflowSpec

/** Where the reader gets its PDF from: a material of a workspace, or a book of the catalog. */
@Suppress("TooManyFunctions") // one function per thing the reader asks of a document
interface ReaderSource {
    /** Whether what is selected can become items of a workspace (cards, questions, pictures). */
    val canGenerate: Boolean

    /** Whether the file can also be opened in the application of the system. */
    val opensOriginals: Boolean

    /** The zoom the person left the document at, known once [info] answered; `null` fits the width. */
    val savedZoom: Float? get() = null

    /** The way of reading the person left the document at, known once [info] answered; `null` follows the app. */
    val savedContinuous: Boolean? get() = null

    /** Whether the text flows, known once [info] answered: there are no pages until [arrange]. */
    val flowing: Boolean get() = false

    suspend fun info(): Result<ReaderInfo>

    /** Lays a flowing book out, answering its pages and the one to show; [from] is the page on screen until now. */
    suspend fun arrange(spec: ReflowSpec, from: Int?): Result<BookArrangement> =
        fail(ErrorCode.UNSUPPORTED_FILE, "Este documento não é diagramado.")

    suspend fun outline(): Result<ReaderOutline>

    suspend fun page(number: Int, scale: Double): Result<PageImage>

    suspend fun layout(number: Int): Result<PageLayout>

    suspend fun search(text: String): Result<ReaderSearch>

    suspend fun locate(page: Int, quote: String): Result<ReaderLocation>

    /** The drawings on the pages. */
    suspend fun loadInk(): Result<List<InkMark>> = Result.Ok(emptyList())

    /** Writes drawings as they are now. */
    suspend fun saveInk(marks: List<InkMark>): Result<EmptyOutput> = Result.Ok(EmptyOutput())

    /** Remembers where the person is. */
    suspend fun savePosition(page: Int, zoom: Float?, continuous: Boolean)

    /** What the person does in the reader, for the time of reading. */
    suspend fun interact() = Unit

    /** The reader went off the screen: nothing more of it is counted. */
    suspend fun leave() = Unit

    /** The study timer, to be shown in the reader; `null` where reading is not counted. */
    suspend fun timer(): TimeState? = null

    /** Seconds of reading of this document today. */
    suspend fun documentSeconds(): Int = 0

    /** Counts, or lets go, the time that went by after the idle limit. */
    suspend fun answerMissed(count: Boolean) = Unit

    /** Opens the file in the application of the system; the reason it could not be, or `null`. */
    suspend fun openOriginal(): String? = null

    /** The reader was closed: the file can be let go. */
    suspend fun close() = Unit
}

/** The original PDF of a material of the open workspace. */
@Suppress("TooManyFunctions") // one function per thing the reader asks of a document
class MaterialSource(
    private val core: CoreApi,
    private val workspaceId: Int,
    private val materialId: Int,
    /** Told each page that was remembered, so the lists show it without reading them again. */
    private val placed: (Int) -> Unit = {},
) : ReaderSource {
    private var saved: Int? = null

    override val canGenerate get() = true

    private val document = InkDocument.Material(workspaceId, materialId)

    override suspend fun loadInk() = core.ink.load(document)

    override suspend fun saveInk(marks: List<InkMark>) = core.ink.save(document, marks)

    override val opensOriginals: Boolean get() = core.library.opensOriginals

    override suspend fun info() = core.reader.info(ReaderTargetInput(workspaceId, materialId))

    override suspend fun outline() = core.reader.outline(ReaderTargetInput(workspaceId, materialId))

    override suspend fun page(number: Int, scale: Double) =
        core.reader.page(ReaderRenderInput(workspaceId, materialId, number, scale))

    override suspend fun layout(number: Int) = core.reader.layout(ReaderPageInput(workspaceId, materialId, number))

    override suspend fun search(text: String) = core.reader.search(ReaderSearchInput(workspaceId, materialId, text))

    override suspend fun locate(page: Int, quote: String): Result<ReaderLocation> =
        core.reader.locate(ReaderLocateInput(workspaceId, materialId, page, quote))

    override suspend fun savePosition(page: Int, zoom: Float?, continuous: Boolean) {
        if (page == saved) return
        saved = page
        if (core.reader.savePosition(ReaderPageInput(workspaceId, materialId, page)) is Result.Ok) placed(page)
    }

    override suspend fun interact() {
        core.time.activity(TimeActivityInput(workspaceId, ActivitySource.READING, materialId = materialId))
    }

    override suspend fun leave() {
        core.time.leave(TimeLeaveInput(workspaceId, ActivitySource.READING, materialId))
    }

    override suspend fun timer(): TimeState? = (core.time.state(WorkspaceOnlyInput(workspaceId)) as? Result.Ok)?.data

    override suspend fun documentSeconds(): Int {
        val input = DocumentTimeInput(workspaceId, materialId = materialId)
        return (core.time.documentSeconds(input) as? Result.Ok)?.data ?: 0
    }

    override suspend fun answerMissed(count: Boolean) {
        val workspace = WorkspaceOnlyInput(workspaceId)
        if (count) core.time.acceptMissed(workspace) else core.time.dismissMissed(workspace)
    }

    override suspend fun openOriginal(): String? =
        (core.library.openOriginal(MaterialIdInput(workspaceId, materialId)) as? Result.Fail)?.error?.message
}

/** A book of the catalog: no workspace, nothing to generate, and where the person is is kept for the book. */
@Suppress("TooManyFunctions") // one function per thing the reader asks of a document
class BookSource(
    private val core: CoreApi,
    private val root: String,
    private val uid: String,
    /** The format the person chose to open the book with, when it is not the usual one. */
    private val format: String? = null,
    /** The workspace the person is in as they read; `null` on the list of workspaces. */
    private val workspace: () -> Int? = { null },
) : ReaderSource {
    private var zoom: Float? = null
    private var flows = false
    override val flowing get() = flows

    override suspend fun arrange(spec: ReflowSpec, from: Int?) = core.acervo.reader.arrange(root, uid, spec, from)
    private var continuous: Boolean? = null

    override val canGenerate get() = false

    override suspend fun loadInk() = core.ink.load(InkDocument.Book(uid))

    override suspend fun saveInk(marks: List<InkMark>) = core.ink.save(InkDocument.Book(uid), marks)

    override val opensOriginals get() = false

    override val savedZoom get() = zoom

    override val savedContinuous get() = continuous

    override suspend fun info(): Result<ReaderInfo> = when (val result = opened()) {
        is Result.Fail -> result

        is Result.Ok -> {
            zoom = result.data.zoom?.toFloat()
            continuous = result.data.continuous
            flows = result.data.flowing
            Result.Ok(result.data.info)
        }
    }

    private suspend fun opened(): Result<BookReaderInfo> {
        core.acervo.reader.openWith(uid, format)
        return core.acervo.reader.info(root, uid)
    }

    override suspend fun outline() = core.acervo.reader.outline(root, uid)

    override suspend fun page(number: Int, scale: Double) = core.acervo.reader.page(root, uid, number, scale)

    override suspend fun layout(number: Int) = core.acervo.reader.layout(root, uid, number)

    override suspend fun search(text: String) = core.acervo.reader.search(root, uid, text)

    override suspend fun locate(page: Int, quote: String) = core.acervo.reader.locate(root, uid, page, quote)

    override suspend fun savePosition(page: Int, zoom: Float?, continuous: Boolean) {
        if (flows) {
            core.acervo.reader.savePosition(root, uid, page, null, continuous)
        } else {
            core.acervo.saveState(uid, page, zoom?.toDouble(), continuous)
        }
    }

    override suspend fun interact() {
        core.time.bookActivity(BookActivityInput(uid, workspace()))
    }

    override suspend fun leave() {
        core.time.leaveBook(uid)
    }

    override suspend fun timer(): TimeState? {
        val id = workspace() ?: return core.time.bookState()
        return (core.time.state(WorkspaceOnlyInput(id)) as? Result.Ok)?.data
    }

    override suspend fun documentSeconds(): Int =
        (core.time.documentSeconds(DocumentTimeInput(bookUid = uid)) as? Result.Ok)?.data ?: 0

    override suspend fun answerMissed(count: Boolean) {
        val id = workspace()
        when {
            id == null -> core.time.answerBookMissed(count)
            count -> core.time.acceptMissed(WorkspaceOnlyInput(id))
            else -> core.time.dismissMissed(WorkspaceOnlyInput(id))
        }
    }

    override suspend fun close() {
        core.acervo.reader.release(root, uid)
    }
}
