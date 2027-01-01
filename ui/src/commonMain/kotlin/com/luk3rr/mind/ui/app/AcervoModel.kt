/*
 * Filename: AcervoModel.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.acervo.BookDetails
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.acervo.CatalogView
import com.luk3rr.mind.core.acervo.ScanProgress
import com.luk3rr.mind.core.acervo.ScanReport
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.library.ReadFilter
import com.luk3rr.mind.core.listing.NaturalKey
import com.luk3rr.mind.core.listing.NaturalOrder
import com.luk3rr.mind.core.listing.sliceOf
import com.luk3rr.mind.core.sync.FilesStatus
import com.luk3rr.mind.ui.controls.PanelWidth
import com.luk3rr.mind.ui.reader.InkSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private const val FOLDER_KEY = "acervo.folder"
private const val ORDER_KEY = "acervo.order"
private const val FILTER_KEY = "acervo.show"
private const val READ_KEY = "acervo.read"
private const val REFRESH_WHILE_SCANNING_MS = 1_000L

/** How the books of the Acervo are put in order. */
enum class BookOrder(val label: String, val key: String) {
    NEWEST("Mais recentes", "newest"),
    NAME("Nome (A a Z)", "name"),
    NAME_REVERSED("Nome (Z a A)", "name-desc"),
    OPENED("Aberto por último", "opened"),
    ;

    companion object {
        fun of(key: String?): BookOrder = entries.firstOrNull { it.key == key } ?: NAME
    }
}

/** Which books the catalog shows: the visible ones (the default), the hidden ones or all of them. */
enum class BookFilter(val label: String, val key: String) {
    VISIBLE("Visíveis", "visible"),
    HERE("Neste aparelho", "here"),
    HIDDEN("Ocultos", "hidden"),
    ALL("Todos", "all"),
    ;

    fun accepts(book: BookView): Boolean = when (this) {
        VISIBLE -> !book.hidden
        HERE -> !book.hidden && book.here
        HIDDEN -> book.hidden
        ALL -> true
    }

    companion object {
        fun of(key: String?): BookFilter = entries.firstOrNull { it.key == key } ?: VISIBLE
    }
}

private fun ReadFilter.keeps(book: BookView): Boolean {
    val wanted = this == ReadFilter.READ
    return this == ReadFilter.ALL || book.read == wanted
}

/**
 * The books the [filter] and [read] let through whose name or author has every word of [query] (ignoring case and
 * accents), in the [order] chosen.
 */
internal fun visibleBooks(
    all: List<BookView>,
    query: String,
    order: BookOrder,
    filter: BookFilter = BookFilter.VISIBLE,
    read: ReadFilter = ReadFilter.ALL,
): List<BookView> {
    val shown = all.filter { filter.accepts(it) && read.keeps(it) }
    val found = sliceOf(shown, query, 1, shown.size.coerceAtLeast(1)) { "${it.title} ${it.author}" }.matched
    val byName = compareBy<BookView> { NaturalKey(it.title) }.thenBy(NaturalOrder) { it.relPath }
    return when (order) {
        BookOrder.NAME -> found.sortedWith(byName)

        BookOrder.NAME_REVERSED -> found.sortedWith(byName.reversed())

        // Books never opened go to the end.
        BookOrder.OPENED ->
            found.sortedWith(
                compareBy<BookView> { it.openedAt == null }.thenByDescending { it.openedAt.orEmpty() }.then(byName),
            )

        BookOrder.NEWEST -> found.sortedWith(compareByDescending<BookView> { it.modifiedMs }.then(byName))
    }
}

/** What stands between the folder chosen and the catalog being shown. */
internal fun refusedFolder(path: String): String? = if (path.isBlank()) "Informe a pasta dos livros." else null

/** The screen of the Acervo: the folder, the catalog of books and the scan. */
@Suppress("TooManyFunctions") // a state holder: one small function per thing the person can do
class AcervoModel(
    private val core: () -> CoreApi?,
    private val memory: SessionMemory?,
    /** How the person scrolls PDFs in general, which a book that was never opened starts from. */
    private val scrolling: () -> Boolean = { false },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    /** The queue of the files arriving from other devices, once synchronization is on. */
    private val transfers: () -> StateFlow<FilesStatus>? = { null },
    /** What the person draws with, shared with the readers of the materials. */
    private val pens: InkSettings = InkSettings(memory),
    /** The letter and the colors of the flowing books. */
    private val letters: FlowingSettings = FlowingSettings(memory),
    /** How wide the side panel of the reader is. */
    private val panelWidth: PanelWidth = PanelWidth(),
) {
    /** Whether this device keeps a catalog of books. */
    val available: Boolean get() = core()?.acervo?.available == true

    private var chosen: String? by mutableStateOf(memory?.preference(FOLDER_KEY)?.takeIf { it.isNotBlank() })

    /** Whether the folder of the books is the platform's and not the person's to choose (the tablet). */
    val fixed: Boolean get() = core()?.acervo?.fixedFolder != null

    /** The folder of the books, kept on this device only. */
    val root: String? get() = core()?.acervo?.fixedFolder ?: chosen

    /** The bytes free where the books are, as of the last time the catalog was read. */
    var free: Long? by mutableStateOf(null)
        private set

    /** The files arriving, while synchronization is on. */
    val queue: StateFlow<FilesStatus>? get() = transfers()

    /** What adding and fetching copies of books do. */
    val copies = BookCopiesModel({ core()?.acervo }, ::load, scope)
    var view: CatalogView? by mutableStateOf(null)
        private set
    var problem: String? by mutableStateOf(null)
        private set
    var query by mutableStateOf("")
    var order by mutableStateOf(BookOrder.of(memory?.preference(ORDER_KEY)))
        private set
    var filter by mutableStateOf(BookFilter.of(memory?.preference(FILTER_KEY)))
        private set
    var readFilter by mutableStateOf(ReadFilter.of(memory?.preference(READ_KEY)))
        private set
    var progress: ScanProgress? by mutableStateOf(null)
        private set
    var scanning by mutableStateOf(false)
        private set

    /** What the last scan found. */
    var report: ScanReport? by mutableStateOf(null)
        private set
    var details: BookDetails? by mutableStateOf(null)
        private set

    /** Where the grid of books is scrolled to, kept while a book is read. */
    val grid = LazyGridState()

    /** The books open in windows of their own. */
    val windows = mutableStateListOf<DetachedBook>()
    private var scan: Job? = null
    private val covers = mutableMapOf<String, ImageBitmap?>()

    private val api get() = core()?.acervo

    fun orderBy(next: BookOrder) {
        order = next
        memory?.savePreference(ORDER_KEY, next.key)
    }

    fun show(next: BookFilter) {
        filter = next
        memory?.savePreference(FILTER_KEY, next.key)
    }

    fun showRead(next: ReadFilter) {
        readFilter = next
        memory?.savePreference(READ_KEY, next.key)
    }

    /** Tells the core the folder of this device, so what arrives with no screen open has a place to go. */
    fun attach() {
        api?.useFolder(root)
    }

    /** The catalog changed on its own: another device or a download. */
    fun refresh() {
        scope.launch { load() }
    }

    /** Reads the catalog of the folder, without looking at the folder's files. */
    suspend fun load() {
        val acervo = api ?: return
        when (val result = acervo.load(root)) {
            is Result.Ok -> {
                view = result.data
                problem = null
            }

            is Result.Fail -> problem = result.error.message
        }
        free = acervo.freeSpace()
    }

    /** Uses [path] as the folder of the books when it can be reached, then looks at it. */
    suspend fun choose(path: String): Boolean {
        val acervo = api ?: return false
        val typed = path.trim()
        val result = if (refusedFolder(typed) == null) acervo.load(typed) else null
        val reached = (result as? Result.Ok)?.data?.takeIf { it.folderAvailable }
        problem = when {
            reached != null -> null
            result == null -> refusedFolder(typed)
            else -> (result as? Result.Fail)?.error?.message ?: "Esta pasta não foi encontrada."
        }
        if (reached != null) {
            chosen = typed
            acervo.useFolder(typed)
            memory?.savePreference(FOLDER_KEY, typed)
            view = reached
            report = null
            startScan()
        }
        return reached != null
    }

    /** Looks at the folder again; the books appear, and then get their covers, as they are read. */
    fun startScan() {
        val folder = root ?: return
        if (scanning || api == null) return
        scanning = true
        problem = null
        scan = scope.launch {
            try {
                coroutineScope {
                    val refresh = launch {
                        while (true) {
                            delay(REFRESH_WHILE_SCANNING_MS)
                            load()
                        }
                    }
                    try {
                        finishScan(checkNotNull(api).scan(folder) { progress = it })
                    } finally {
                        refresh.cancel()
                    }
                }
            } finally {
                scanning = false
                progress = null
                load()
            }
        }
    }

    private fun finishScan(result: Result<ScanReport>) {
        when (result) {
            is Result.Ok -> report = result.data
            is Result.Fail -> problem = result.error.message
        }
    }

    /** Stops the scan; what was already read stays in the catalog. */
    fun cancelScan() {
        scan?.cancel()
    }

    /** The picture of the cover of a book, `null` while it is not made. */
    suspend fun cover(book: BookView): ImageBitmap? {
        if (!book.coverReady) return null
        val key = "${book.uid}#${book.modifiedMs}"
        if (key in covers) return covers[key]
        val bytes = (api?.cover(book.uid) as? Result.Ok)?.data
        return bytes?.let(::decodePicture).also { covers[key] = it }
    }

    private fun readerOf(uid: String, folder: String, api: CoreApi): ReaderModel = ReaderModel(
        api,
        0,
        ReaderTarget(0),
        ReadingMode(initial = scrolling(), pens = pens, letters = letters, panelWidth = panelWidth),
        BookSource(api, folder, uid, memory?.preference(openingKey(uid))) { workspace() },
    )

    /** The reading of a book, for its tab; `null` while the folder of the books is not known. */
    fun sessionOf(uid: String): PdfSession? {
        val folder = root ?: return null
        val api = core() ?: return null
        return PdfSession(readerOf(uid, folder, api), NovoItemModel(api, 0))
    }

    /** The workspace the person is in, whose settings the time of reading follows; set by the app. */
    var workspace: () -> Int? = { null }

    /** Opens a book in the reader of the app; set by the app, which keeps the tabs of the open PDFs. */
    var open: (BookView) -> Unit = {}

    /** Called when a book goes to a window of its own, so that its tab goes away. */
    var detached: (String) -> Unit = {}

    /** Opens a book with another of its formats, which this device remembers for the next times. */
    fun openAs(book: BookView, format: String) {
        memory?.savePreference(openingKey(book.uid), format)
        // What is open shows the other format until it is opened anew.
        windows.firstOrNull { it.book.uid == book.uid }?.let(::closeWindow)
        detached(book.uid)
        open(book)
    }

    private fun openingKey(uid: String) = "book-format-$uid"

    /** Opens a book in a window of its own, or brings its window to the front. */
    fun openWindow(book: BookView, page: Int? = null) {
        val folder = root ?: return
        val api = core() ?: return
        val shown = windows.firstOrNull { it.book.uid == book.uid }
        if (shown != null) {
            shown.raised += 1
        } else {
            windows.add(DetachedBook(book, readerOf(book.uid, folder, api), NovoItemModel(api, 0)))
        }
        detached(book.uid)
        if (page != null) windows.firstOrNull { it.book.uid == book.uid }?.model?.visit(page)
    }

    fun closeWindow(window: DetachedBook) {
        windows.remove(window)
        release(window.model)
    }

    /** Lets the file of a book go once nothing shows it, then reads the catalog with where the person stopped. */
    fun release(model: ReaderModel) {
        scope.launch {
            model.close()
            load()
        }
    }

    /** Remembers where the person is in a book that leaves the screen. */
    fun keep(model: ReaderModel) {
        if (view?.canWrite != true) return
        scope.launch {
            model.savePosition()
            load()
        }
    }

    /** The window of a book, when it has one, comes to the front; `false` when it has none. */
    fun raiseWindow(uid: String, page: Int? = null): Boolean {
        val shown = windows.firstOrNull { it.book.uid == uid } ?: return false
        shown.raised += 1
        if (page != null) shown.model.visit(page)
        return true
    }

    suspend fun showDetails(book: BookView) {
        details = (api?.details(book.uid) as? Result.Ok)?.data
    }

    fun closeDetails() {
        details = null
    }

    /** Takes the book back to page 1; `null` when it worked, else what to tell the person. */
    suspend fun resetProgress(book: BookView): String? = change { it.resetProgress(book.uid) }

    /** Gives the book the name the person typed; `null` goes back to the name of its files. `null` when it worked. */
    suspend fun rename(book: BookView, title: String?): String? = change { it.rename(book.uid, title) }

    /** Hides the book from the catalog, or shows it again; `null` when it worked. */
    suspend fun setHidden(book: BookView, hidden: Boolean): String? = change { it.setHidden(book.uid, hidden) }

    /** Marks the book as read, or as not read; `null` when it worked. */
    suspend fun setRead(book: BookView, read: Boolean): String? = change { it.setRead(book.uid, read) }

    /** Takes the book out of the catalog (its file stays where it is); `null` when it worked. */
    suspend fun remove(book: BookView): String? = change { it.remove(book.uid) }

    private suspend fun change(action: suspend (com.luk3rr.mind.core.AcervoApi) -> Result<*>): String? {
        val acervo = api ?: return "O acervo não está disponível."
        val result = action(acervo)
        load()
        return (result as? Result.Fail)?.error?.message
    }

    /** The person left the screen: what is running for it stops, the books in windows stay open. */
    fun leave() {
        cancelScan()
    }
}

/** One book open in a window of its own. */
class DetachedBook(val book: BookView, val model: ReaderModel, val novo: NovoItemModel) {
    /** Counts the times the window was asked to come to the front. */
    var raised by mutableStateOf(0)

    /** Whether this window has the focus. */
    var focused by mutableStateOf(false)
}
