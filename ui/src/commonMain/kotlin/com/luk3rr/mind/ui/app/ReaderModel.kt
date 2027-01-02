/*
 * Filename: ReaderModel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.acervo.BookArrangement
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.core.contract.ReaderHit
import com.luk3rr.mind.core.contract.ReaderInfo
import com.luk3rr.mind.core.contract.ReaderSearch
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.reader.ReflowSpec
import com.luk3rr.mind.ui.controls.PanelWidth
import com.luk3rr.mind.ui.reader.InkState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The longest passage that can be asked to be found on a page. */
private const val LONGEST_QUOTE = 2000
private const val LONGEST_SEARCH = 200

/** What the reader is asked to open: a material, and optionally a page and a passage cited on it. */
data class ReaderTarget(val materialId: Int, val page: Int? = null, val quote: String? = null)

/**
 * A request to show a page, at a height on it (in points) or at its very end; a new one scrolls even to the same place
 * again.
 */
class PageJump(val page: Int, val top: Double? = null, val toEnd: Boolean = false)

/**
 * A look at one page: while the person stays on [landed], where they had stopped is not written over. [asked] is the
 * page that was wanted, which a PDF that got shorter may not have.
 */
private class Visit(val asked: Int, var landed: Int = 0)

/** The reader of the PDF of one material: the page being read, the zoom, the search and the cited passage. */
@Suppress("TooManyFunctions") // one small function per thing the person can do in the reader
class ReaderModel(
    private val core: CoreApi,
    private val workspaceId: Int,
    val target: ReaderTarget,
    private val reading: ReadingMode = ReadingMode(),
    opened: ReaderSource = MaterialSource(core, workspaceId, target.materialId),
    /** The zoom to open at when the source keeps none of its own. */
    private val leftZoom: Float? = null,
) {
    /** The document, asked through a guard: whatever goes wrong with a PDF is shown, never thrown. */
    private val source: ReaderSource = GuardedSource(opened)

    var info: ReaderInfo? by mutableStateOf(null)
        private set

    /** Whether the text flows: the zoom is the size of its letter, and there is no drawing and no area to cut. */
    var flowing by mutableStateOf(false)
        private set

    /** Counts the layouts of a flowing book: what was drawn before the last one is stale. */
    var arrangement by mutableStateOf(0)
        private set
    private val arranging = Mutex()

    /** How wide the side panel is. */
    val panelWidth: PanelWidth get() = reading.panelWidth

    /** The letter and the colors of flowing books. */
    val letters: FlowingSettings get() = reading.letters

    /** Why the PDF could not be opened. */
    var failure: String? by mutableStateOf(null)
        private set

    /** What went wrong with the last thing asked of an open PDF. */
    var error: String? by mutableStateOf(null)
        private set
    var page by mutableStateOf(1)
        private set

    /** The table of contents of the PDF; empty when it has none. */
    var outline: List<OutlineEntry> by mutableStateOf(emptyList())
        private set

    /** Where the pages are looking, which the way of reading and the keys share. */
    internal val spot = ViewSpot()

    /** True while a text field of the reader has the focus: the letters of the shortcuts are being typed then. */
    internal var typing = false

    /** The `/` key took the person to the search and its character has not arrived yet: it must not be written. */
    internal var slashPending = false

    /** The panel at the side of the pages. */
    internal val side = ReaderSide()
    var jump: PageJump? by mutableStateOf(null)
        private set

    private var visit: Visit? = null

    /** Why the page on screen is not the one asked for; gone once the person leaves it. */
    var notice: String? by mutableStateOf(null)
        private set

    /** The chosen zoom (1 is a point for each dp), or `null` to fit the width. */
    var zoom: Float? by mutableStateOf(null)
        private set

    /** The zooms this document can be seen at, which the pages report from their sizes and the area's. */
    internal var zoomBounds by mutableStateOf(ZoomBounds())
        private set

    /** Whether the zoom brought back from an earlier visit still has to be held to the bounds. */
    internal var unheldZoom by mutableStateOf(false)
        private set

    /** Why the last page that was asked for could not be drawn, while that is what [error] says. */
    private var drawFailure: String? = null

    /** Whether the pages are scrolled one after the other; the person's choice for every PDF. */
    val continuous: Boolean get() = reading.continuous
    var query by mutableStateOf("")
        private set

    /** What the last search found, or `null` before one. */
    var found: ReaderSearch? by mutableStateOf(null)
        private set
    var hitIndex by mutableStateOf(0)
        private set

    /** The text [found] answers, which is searched again when a flowing book is laid out anew. */
    private var searched = ""

    /** The boxes of the cited passage, on the page of the target. */
    var cited: List<PageBox> by mutableStateOf(emptyList())
        private set

    /** The lines of the pages that were read to choose text on them, with the place of every character. */
    internal val layouts = mutableStateMapOf<Int, PageLayout>()

    /** The page being read for its text, while that takes place: a page that is a picture takes a few seconds. */
    var waitingFor: Int? by mutableStateOf(null)
        private set
    private val layoutLock = Mutex()

    /** Where the pages are on screen, for the pointer. */
    internal val geometry = PageGeometry()

    /** Whether the selection was made with a finger or the pen: it has grips then. */
    internal var touchSelection by mutableStateOf(false)

    private val inkWrites = Mutex()

    /** Writes go on their own, so that closing the reader right after a stroke does not lose it. */
    private val inkScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    /** The drawing over the pages. */
    val ink = InkState(reading.pens) { marks ->
        inkScope.launch {
            inkWrites.withLock {
                (source.saveInk(marks) as? Result.Fail)?.let { error = it.error.message }
            }
        }
    }

    /** Reads the drawings, after what is still being written. */
    suspend fun loadInk() = inkWrites.withLock {
        when (val result = source.loadInk()) {
            is Result.Fail -> error = result.error.message
            is Result.Ok -> ink.load(result.data)
        }
    }

    /** What is marked on the pages. */
    val selection = ReaderSelection(core, workspaceId, target.materialId)

    /** The request for items from the marked passage, while its dialog is up. */
    var generation: SelectionGeneration? by mutableStateOf(null)
        private set

    fun startGeneration(passage: SelectedPassage) {
        generation = SelectionGeneration(
            core,
            workspaceId,
            target.materialId,
            passage.firstPage,
            passage.lastPage,
            passage.text,
        )
    }

    fun closeGeneration() {
        generation = null
    }

    val total: Int get() = info?.pageCount ?: 0

    /** The lines of a page and their characters; read once, then kept. `null` when the page cannot be read. */
    internal suspend fun layoutOf(number: Int): PageLayout? {
        layouts[number]?.let { return it }
        return layoutLock.withLock {
            layouts[number] ?: run {
                waitingFor = number
                try {
                    when (val result = source.layout(number)) {
                        is Result.Fail -> null.also { error = result.error.message }
                        is Result.Ok -> result.data.also { layouts[number] = it }
                    }
                } finally {
                    waitingFor = null
                }
            }
        }
    }

    val opensOriginals: Boolean get() = source.opensOriginals

    /** Whether what is selected can become items of a workspace. */
    val canGenerate: Boolean get() = source.canGenerate

    /** Opens the PDF on the page asked for, or else where the person stopped. */
    suspend fun load() {
        if (info != null || flowing) return
        failure = null
        when (val result = source.info()) {
            is Result.Fail -> failure = result.error.message

            is Result.Ok -> if (source.flowing) {
                source.savedContinuous?.let(reading::restore)
                flowing = true
            } else {
                info = result.data
                val asked = visit?.asked ?: target.page ?: result.data.lastPage ?: 1
                val first = asked.coerceIn(1, result.data.pageCount)
                visit?.let { land(it, first) }
                cited = locate()
                outline = (source.outline() as? Result.Ok)?.data?.entries.orEmpty()
                source.savedContinuous?.let(reading::restore)
                // Held to the bounds only once the pages are on screen, which is when they are known.
                zoom = (source.savedZoom ?: leftZoom)?.takeIf { it > 0f && it.isFinite() }
                unheldZoom = zoom != null
                page = first
                spot.page = first
                jump = PageJump(first, cited.minOfOrNull { it.y })
            }
        }
    }

    /**
     * Lays a flowing book out for [spec] and shows the place the person was at. One layout at a time, and one that
     * started is finished: the page on screen and the place it stands for must not come apart.
     */
    suspend fun arrange(spec: ReflowSpec) = withContext(NonCancellable) {
        arranging.withLock {
            when (val result = source.arrange(spec, page.takeIf { info != null })) {
                is Result.Fail -> if (info == null) failure = result.error.message else error = result.error.message
                is Result.Ok -> arranged(result.data)
            }
        }
    }

    private suspend fun arranged(laid: BookArrangement) {
        val contents = (source.outline() as? Result.Ok)?.data?.entries.orEmpty()
        layouts.clear()
        // What was selected is a place in the pages that went.
        selection.clear()
        // The results are places in the pages, which changed: the same text is searched in the new ones.
        found = found?.let { (source.search(searched) as? Result.Ok)?.data }
        hitIndex = found?.hits?.indexOfFirst { it.page >= laid.page }?.coerceAtLeast(0) ?: 0
        outline = contents
        // A point of the page for each dp of the screen, which is what the page was laid out for.
        zoom = 1f
        page = laid.page
        spot.page = laid.page
        spot.offset = 0
        info = laid.info
        arrangement += 1
        jump = PageJump(laid.page)
    }

    /**
     * Shows [asked] because something pointed to it, such as a mention: it does not count as where the person stopped
     * until they go to another page. A page the PDF does not have becomes the last one.
     */
    fun visit(asked: Int) {
        val look = Visit(asked)
        visit = look
        if (total == 0) return
        page = asked.coerceIn(1, total)
        spot.page = page
        jump = PageJump(page)
        land(look, page)
    }

    private fun land(look: Visit, shown: Int) {
        look.landed = shown
        notice = "O PDF tem $total páginas; abri na última.".takeIf { look.asked > total }
    }

    /** The person is on [next]: leaving the page that was visited makes it reading like any other. */
    private fun moved(next: Int) {
        if (visit?.let { it.landed != next } == true) {
            visit = null
            notice = null
        }
    }

    private suspend fun locate(): List<PageBox> {
        val on = target.page?.takeIf { it <= total }
        val quote = target.quote?.take(LONGEST_QUOTE)?.takeIf { it.isNotEmpty() }
        if (on == null || quote == null) return emptyList()
        return (source.locate(on, quote) as? Result.Ok)?.data?.rects.orEmpty()
    }

    fun goTo(next: Int, toEnd: Boolean = false) {
        if (total == 0) return
        page = next.coerceIn(1, total)
        moved(page)
        jump = PageJump(page, toEnd = toEnd)
    }

    /** The page the person scrolled to. */
    fun seen(next: Int) {
        if (next in 1..total) {
            page = next
            moved(next)
        }
    }

    /** Moves the zoom one step closer or farther from [shown], the zoom on screen; of a flowing book, its letter. */
    fun zoomBy(closer: Boolean, shown: Float) {
        if (flowing) letters.step(closer) else zoomTo(zoomStep(shown, closer))
    }

    /** How much two fingers may shrink and grow the pages from [shown]. */
    internal fun pinchRange(shown: Float): ClosedFloatingPointRange<Float> = if (flowing) {
        LETTER_SIZES.first.toFloat() / letters.letter..LETTER_SIZES.last.toFloat() / letters.letter
    } else {
        zoomBounds.min / shown..zoomBounds.max / shown
    }

    /** Takes what two fingers did, [factor] times the [shown] zoom, holding the point [at]. */
    internal fun pinched(factor: Float, shown: Float, at: Offset) {
        if (flowing) {
            letters.scale(factor)
        } else {
            spot.anchor = at
            zoomTo(shown * factor)
        }
    }

    /** Back to where the zoom starts: the width of a page, or the usual letter of a flowing book. */
    fun resetZoom() {
        if (flowing) letters.reset() else fit()
    }

    /**
     * The zooms the pages can be seen at. A zoom brought back from an earlier visit that is outside them, left by
     * another screen or an older version, is brought inside.
     */
    internal fun boundTo(bounds: ZoomBounds) {
        zoomBounds = bounds
        if (unheldZoom) {
            unheldZoom = false
            zoom = zoom?.coerceIn(bounds.min, bounds.max)
        }
    }

    /** The pages keep the point on screen: the screen rescales its scroll, so there is no jump to ask for. */
    fun zoomTo(value: Float) {
        if (flowing) return
        zoom = value.coerceIn(zoomBounds.min, zoomBounds.max)
    }

    fun fit() {
        if (flowing) return
        zoom = null
    }

    /** Changes the way of reading and remembers it; the screen keeps the point that was on screen. */
    fun readContinuously(continuous: Boolean) {
        if (!continuous && spot.page in 1..total) page = spot.page
        reading.choose(continuous)
    }

    fun type(text: String) {
        query = text.take(LONGEST_SEARCH)
    }

    suspend fun search() {
        val text = query.trim()
        if (text.isEmpty()) return
        when (val result = source.search(text)) {
            is Result.Fail -> error = result.error.message

            is Result.Ok -> {
                error = null
                searched = text
                found = result.data
                showHit(0)
            }
        }
    }

    fun moveHit(step: Int) {
        val count = found?.hits?.size ?: 0
        if (count > 0) showHit((hitIndex + step + count) % count)
    }

    private fun showHit(index: Int) {
        hitIndex = index
        val hit = found?.hits?.getOrNull(index) ?: return
        page = hit.page
        moved(page)
        jump = PageJump(hit.page, hit.rects.minOfOrNull { it.y })
    }

    /** The occurrences on a page, each with whether it is the current one. */
    fun hitsOn(number: Int): List<Pair<ReaderHit, Boolean>> = found?.hits.orEmpty().mapIndexedNotNull { index, hit ->
        (hit to (index == hitIndex)).takeIf { hit.page == number }
    }

    fun citedOn(number: Int): List<PageBox> = if (number == target.page) cited else emptyList()

    suspend fun image(number: Int, scale: Double): PageImage? = when (val result = source.page(number, scale)) {
        is Result.Fail -> null.also { drawingFailed(result.error.message) }

        is Result.Ok -> result.data.also {
            if (error != null && error == drawFailure) error = null
        }
    }

    /** One miniature at a time, so that they wait behind the pages being read. */
    private val miniatures = Mutex()

    /** The small picture of a page for the list of pages; `null`, without complaint, when it cannot be drawn. */
    internal suspend fun miniature(number: Int, scale: Double): PageImage? = miniatures.withLock {
        (source.page(number, scale) as? Result.Ok)?.data
    }

    internal fun drawingFailed(reason: String) {
        drawFailure = reason
        error = reason
    }

    suspend fun savePosition() {
        if (total > 0 && visit == null) arranging.withLock { source.savePosition(page, zoom, continuous) }
    }

    /** What the person does in the reader counts as reading time while the automatic counting is on. */
    suspend fun interact() {
        source.interact()
    }

    /** A sign of the person on the reader; before the document opens there is nothing being read. */
    suspend fun touched() {
        if (info != null) source.interact()
    }

    suspend fun leave() = source.leave()

    /** The timer and what this document got of today; `null` where reading is not counted. */
    suspend fun readingTime(): ReadingTime? = source.timer()?.let { ReadingTime(it, source.documentSeconds()) }

    suspend fun answerMissed(count: Boolean) = source.answerMissed(count)

    suspend fun openOriginal() {
        error = source.openOriginal()
    }

    /** The reader was closed: the file can be let go. */
    suspend fun close() = source.close()
}
