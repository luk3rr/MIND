/*
 * Filename: BibliotecaModel.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.ChunkLabelInput
import com.luk3rr.mind.core.contract.ChunkPage
import com.luk3rr.mind.core.contract.ChunkRole
import com.luk3rr.mind.core.contract.ChunksInput
import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialReadInput
import com.luk3rr.mind.core.contract.MaterialRenameInput
import com.luk3rr.mind.core.contract.MaterialSubjectInput
import com.luk3rr.mind.core.contract.MaterialTagsInput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SearchHit
import com.luk3rr.mind.core.contract.SearchInput
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeLeaveInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.ingestion.MaterialFile
import com.luk3rr.mind.core.library.ReadFilter
import com.luk3rr.mind.core.reader.reachedEnd
import com.luk3rr.mind.core.sync.FileStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How many covers are kept drawn: a few screens of them, however many materials there are. */
private const val KEPT_COVERS = 120

/** The most chunks one read brings, when looking for the one that holds a passage. */
private const val CHUNKS_PER_READ = 200
private const val MEGABYTE = 1024.0 * 1024.0
private const val TENTH = 10

/** "1,5 MB": a size in megabytes with one decimal. */
internal fun megabytes(bytes: Long): String {
    val tenths = Math.round(bytes / MEGABYTE * TENTH)
    return "${tenths / TENTH},${tenths % TENTH} MB"
}

/** Which screen of the library is showing. */
sealed interface LibraryView {
    data object Materials : LibraryView

    /** The chunks of a material; [role] is a role name, `none` or `null` for all, [focus] the chunk asked for. */
    data class Chunks(val material: MaterialView, val role: String?, val focus: Int? = null) : LibraryView

    /** The hits of a search; [within] says which tags narrowed it, empty when it looked everywhere. */
    data class Results(val query: String, val within: String = "") : LibraryView
}

private fun MaterialView.beingRead() = status == "queued" || status == "importing"

/** What the person is told when a change is refused: the fields' messages, else the general one. */
private fun Result.Fail.message(): String = error.fields?.joinToString(" ") { it.message } ?: error.message

/** The states in which opening a material puts its original first without asking (it would come by itself anyway). */
private val AUTO_FIRST = setOf(FileStage.QUEUED, FileStage.WAITING, FileStage.FAILED)

/** Files waiting for the decision about the [repeated] names that are already in the library. */
class PendingAdd(val items: List<PickedItem>, val repeated: List<String>, val truncated: Boolean)

/** What the person decides about the files that are already in the library. */
enum class RepeatedChoice { ADD_ALL, SKIP, CANCEL }

/** The library of a workspace: the materials, their chunks (with the roles) and the search. */
@Suppress("TooManyFunctions") // one small function per thing the person can do in the library
class BibliotecaModel(
    private val core: CoreApi,
    private val workspaceId: Int,
    /** The originals that come from the paired devices; `null` where synchronization does not exist. */
    val originals: LibraryOriginals? = null,
    private val sorting: MaterialSorting = MaterialSorting(),
) {
    /** The materials whose original file is not on this device. */
    var missing: Set<Int> by mutableStateOf(emptySet())
        private set

    /** The material whose original the person tried to open before it arrived. */
    var arriving: MaterialView? by mutableStateOf(null)
        private set

    /** Reads again which originals are not here (one arrived, or the list changed). */
    suspend fun loadMissing() {
        (core.library.missingOriginals(WorkspaceOnlyInput(workspaceId)) as? Result.Ok)?.let {
            missing = it.data.materialIds.toSet()
        }
    }

    /** The person wants the original of [id] here: it goes first in the queue. */
    suspend fun fetchOriginal(id: Int) {
        originals?.fetch(id)
    }

    /** Tells the person why [material] does not open yet, and puts its original first in the queue. */
    suspend fun openArriving(material: MaterialView) {
        arriving = material
        val state = originals?.let { it.stateOf(it.files.value, material.id) }
        if (state != null && state.stage in AUTO_FIRST) fetchOriginal(material.id)
    }

    fun closeArriving() {
        arriving = null
    }

    var materials: List<MaterialView> by mutableStateOf(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    val materialsPosition = ListPosition()

    /** Where the person is in the covers; kept while the chunks of a material are open. */
    val grid = LazyGridState()
    val order: MaterialOrder get() = sorting.order

    /** The tags, and which of them narrow the list. */
    val narrowing = MaterialFilterState()

    /** Whether the person is marking materials to act on all of them at once. */
    var selecting by mutableStateOf(false)
        private set

    /** The materials the person marked. */
    var selected: Set<Int> by mutableStateOf(emptySet())
        private set

    /** The materials in the order the person asked for. */
    val orderedMaterials: List<MaterialView> get() = order.sort(materials)

    /** The ordered materials that pass the tags chosen. */
    val visibleMaterials: List<MaterialView> get() = narrowing.apply(orderedMaterials)

    fun toggleSelected(id: Int) {
        selected = if (id in selected) selected - id else selected + id
    }

    fun startSelecting() {
        selecting = true
    }

    fun selectAll(ids: List<Int>) {
        selected = selected + ids
    }

    fun clearSelection() {
        selected = emptySet()
        selecting = false
    }

    // In the order they were last shown, so the ones dropped are the ones seen longest ago.
    private val covers = linkedMapOf<Int, ImageBitmap>()

    /** The cover of [id] when it is already drawn. */
    fun drawnCover(id: Int): ImageBitmap? = covers[id]

    /** The first page of a PDF as its cover; `null` while there is none to show (no file here, or not a PDF). */
    suspend fun cover(material: MaterialView): ImageBitmap? {
        val drawn = covers.remove(material.id) ?: keptCover(material) ?: return null
        covers[material.id] = drawn
        while (covers.size > KEPT_COVERS) covers.remove(covers.keys.first())
        return drawn
    }

    /** The cover the core keeps in a file; one that cannot be shown is asked for again, drawn anew. */
    private suspend fun keptCover(material: MaterialView): ImageBitmap? {
        val readable = material.kind == "pdf" && material.status == "indexed" && material.id !in missing
        if (!readable) return null
        val input = MaterialIdInput(workspaceId, material.id)
        val kept = coverBytes(input, redraw = false) ?: return null
        return decoded(kept) ?: coverBytes(input, redraw = true)?.let { decoded(it) }
    }

    private suspend fun coverBytes(input: MaterialIdInput, redraw: Boolean) =
        (core.library.cover(input, redraw) as? Result.Ok)?.data

    private suspend fun decoded(bytes: ByteArray) = withContext(Dispatchers.Default) { decodePicture(bytes) }

    fun toggleTag(tag: String) {
        narrowing.toggleTag(tag)
    }

    fun showRead(read: ReadFilter) {
        narrowing.showRead(read)
    }

    fun clearFilter() {
        narrowing.clear()
    }

    /** Searches the same text again, without the tags. */
    suspend fun searchEverywhere() {
        clearFilter()
        search()
    }

    /** The reader remembered [page] of a material; reaching its end marked it as read. */
    fun placed(id: Int, page: Int) {
        materials = materials.map {
            val ended = it.id == id && reachedEnd(it.lastPage, page, it.pageCount)
            if (it.id == id) it.copy(lastPage = page, read = it.read || ended) else it
        }
    }

    /** Takes what the library answered as the list now. */
    private fun adopt(list: MaterialList) {
        materials = list.materials
        narrowing.update(list)
        selected = selected.filter { id -> list.materials.any { it.id == id } }.toSet()
    }

    /** Adds and takes away tags of the [ids]; the message says why it was refused. */
    suspend fun changeTags(ids: Collection<Int>, add: List<String>, remove: List<String>): String? =
        when (val result = core.tags.changeTags(MaterialTagsInput(workspaceId, ids.toList(), add, remove))) {
            is Result.Ok -> {
                adopt(result.data)
                null
            }

            is Result.Fail -> result.message()
        }

    fun orderBy(next: MaterialOrder) = sorting.orderBy(next)

    var error: String? by mutableStateOf(null)
        private set
    var view: LibraryView by mutableStateOf(LibraryView.Materials)
        private set
    var page: ChunkPage? by mutableStateOf(null)
        private set
    var hits: List<SearchHit> by mutableStateOf(emptyList())
        private set
    var query by mutableStateOf("")

    /** What the last file added did, to tell the person. */
    var addNotice: String? by mutableStateOf(null)
        private set

    // A material that has just been read may still get its automatic analysis, so the list is asked once more.
    private var justRead by mutableStateOf(false)

    /** The extensions of the files that can be added on this device. */
    val extensions: List<String> get() = core.materials.extensions

    /** Whether the original files can be opened on this device. */
    val opensOriginals: Boolean get() = core.library.opensOriginals

    /** Opens the original file of a material; a refusal is told to the person. */
    suspend fun openOriginal(id: Int) {
        error = when (val result = core.library.openOriginal(MaterialIdInput(workspaceId, id))) {
            is Result.Ok -> null
            is Result.Fail -> result.error.message
        }
    }

    /** Whether web pages can be added on this device. */
    val readsWebPages: Boolean get() = core.materials.readsWebPages

    /** Adds a web page as a material; the message says why it was refused, `null` when it was accepted. */
    suspend fun addPage(url: String): String? = when (val result = core.materials.importUrl(workspaceId, url)) {
        is Result.Ok -> {
            addNotice = "A página \"${result.data.title}\" foi adicionada e está sendo baixada."
            load()
            null
        }

        is Result.Fail -> result.message()
    }

    /** Whether a material is still being read or analyzed, so the list is asked again until it ends. */
    val working: Boolean
        get() = justRead || materials.any { it.beingRead() || it.analysis.state == AnalysisState.ANALYZING }

    /** Asks the model to analyze a material; a refusal is told to the person. */
    suspend fun analyze(id: Int) {
        val refusal = when (val result = core.materials.analyze(MaterialIdInput(workspaceId, id))) {
            is Result.Ok -> null
            is Result.Fail -> result.message()
        }
        load()
        if (refusal != null) error = refusal
    }

    /** The files that failed in the last addition, each as "name — reason". */
    var addFailures: List<String> by mutableStateOf(emptyList())
        private set

    /** Whether files are being added, one after the other. */
    var adding by mutableStateOf(false)
        private set

    /** The addition that waits for the person to say what to do with the files the library already has. */
    var pendingAdd: PendingAdd? by mutableStateOf(null)
        private set

    /** Adds one file as a material; it is read in the background and shows up as importing. */
    suspend fun addFile(file: PickedFile) = addFiles(listOf(PickedItem(file.name) { file.bytes }))

    /**
     * Adds files as materials, one at a time, so only one is in memory. Files whose name is already in the library (or
     * repeats inside the choice) are asked about first; the others go in and the failures are listed at the end.
     */
    suspend fun addFiles(items: List<PickedItem>, truncated: Boolean = false) {
        if (items.isEmpty() || adding || pendingAdd != null) return
        val repeated = repeatedAmong(items)
        if (repeated.isEmpty()) {
            addAll(items, 0, truncated)
        } else {
            pendingAdd = PendingAdd(items, repeated.map { it.name }, truncated)
        }
    }

    /** What to do with the files that are already in the library: the choice of the person at the dialog. */
    suspend fun decide(choice: RepeatedChoice) {
        val pending = pendingAdd ?: return
        pendingAdd = null
        when (choice) {
            RepeatedChoice.CANCEL -> Unit

            RepeatedChoice.ADD_ALL -> addAll(pending.items, 0, pending.truncated)

            RepeatedChoice.SKIP -> {
                val skipped = repeatedAmong(pending.items).toSet()
                addAll(pending.items.filterNot { it in skipped }, skipped.size, pending.truncated)
            }
        }
    }

    /** The items whose name is in the library already, or came earlier in the same choice. */
    private fun repeatedAmong(items: List<PickedItem>): List<PickedItem> {
        val known = materials.mapTo(mutableSetOf()) { it.filename.lowercase() }
        return items.filterNot { known.add(core.materials.storedName(it.name).lowercase()) }
    }

    private suspend fun addAll(items: List<PickedItem>, skipped: Int, truncated: Boolean) {
        adding = true
        error = null
        addFailures = emptyList()
        val failures = mutableListOf<String>()
        var added = 0
        try {
            for ((index, item) in items.withIndex()) {
                addNotice = "Adicionando ${index + 1} de ${items.size}…"
                if (addOne(item, failures)) added++
            }
        } finally {
            adding = false
        }
        addFailures = failures
        addNotice = summary(items.size, added, skipped, truncated, items.singleOrNull()?.name)
    }

    private suspend fun addOne(item: PickedItem, failures: MutableList<String>): Boolean {
        val bytes = runCatching { item.read() }.getOrNull()
        if (bytes == null) {
            failures += "${item.name} — não foi possível ler o arquivo."
            return false
        }
        val result = core.materials.importFiles(workspaceId, listOf(MaterialFile(item.name, bytes)))
        var done = false
        when (result) {
            is Result.Ok -> {
                result.data.errors.forEach { failures += "${it.file} — ${it.message}" }
                done = result.data.materials.isNotEmpty()
            }

            is Result.Fail -> failures += "${item.name} — ${result.error.message}"
        }
        load()
        return done
    }

    private fun summary(total: Int, added: Int, skipped: Int, truncated: Boolean, only: String?): String? {
        val parts = buildList {
            when {
                added == 1 && total == 1 && only != null -> add("\"$only\" foi adicionado e está sendo lido.")
                added == 1 -> add("1 arquivo adicionado e sendo lido.")
                added > 1 -> add("$added arquivos adicionados e sendo lidos.")
            }
            if (skipped == 1) add("1 pulado por já existir.")
            if (skipped > 1) add("$skipped pulados por já existirem.")
            if (truncated) add("A pasta tem mais de $MAX_DROPPED_FILES arquivos; o resto foi ignorado.")
        }
        return parts.joinToString(" ").ifEmpty { null }
    }

    suspend fun load() {
        when (val result = core.library.list(WorkspaceOnlyInput(workspaceId))) {
            is Result.Ok -> {
                val reading = materials.filter { it.beingRead() }.map { it.id }.toSet()
                justRead = result.data.materials.any {
                    it.id in reading && !it.beingRead() && it.analysis.state == AnalysisState.NONE
                }
                adopt(result.data)
                error = null
            }

            is Result.Fail -> error = result.error.message
        }
        loadMissing()
        loaded = true
    }

    /** Renames a material; the message says why it was refused, `null` when it was renamed. */
    suspend fun rename(id: Int, title: String): String? = change {
        core.library.rename(MaterialRenameInput(workspaceId, id, title))
    }

    /** Marks a PDF as read, or as not read; a refusal is shown on the screen. */
    suspend fun setRead(id: Int, read: Boolean) {
        change { core.library.setRead(MaterialReadInput(workspaceId, id, read)) }?.let { error = it }
    }

    suspend fun setSubject(id: Int, subject: String): String? = change {
        core.library.setSubject(MaterialSubjectInput(workspaceId, id, subject))
    }

    suspend fun delete(id: Int): String? {
        val result = core.library.delete(MaterialIdInput(workspaceId, id))
        return when (result) {
            is Result.Fail -> result.message()

            is Result.Ok -> {
                if ((view as? LibraryView.Chunks)?.material?.id == id) back()
                load()
                null
            }
        }
    }

    /** Deletes the marked materials and leaves the selection; stops at the first one that is refused, saying why. */
    suspend fun deleteAll(ids: List<Int>): String? {
        for (id in ids) {
            delete(id)?.let { return it }
            selected = selected - id
        }
        clearSelection()
        return null
    }

    private suspend fun <T> change(block: suspend () -> Result<T>): String? = when (val result = block()) {
        is Result.Fail -> result.message()

        is Result.Ok -> {
            load()
            val shown = view as? LibraryView.Chunks
            if (shown !=
                null
            ) {
                materials.firstOrNull { it.id == shown.material.id }?.let { view = shown.copy(material = it) }
            }
            null
        }
    }

    /** Shows the chunks of a material, from [offset] or around [chunkId]. */
    suspend fun openChunks(material: MaterialView, role: String? = null, offset: Int = 0, chunkId: Int? = null) {
        val input = ChunksInput(workspaceId, material.id, offset = offset, chunkId = chunkId, role = role)
        when (val result = core.library.chunks(input)) {
            is Result.Ok -> {
                page = result.data
                view = LibraryView.Chunks(result.data.material, role, chunkId)
                error = null
            }

            is Result.Fail -> error = result.error.message
        }
    }

    suspend fun goTo(offset: Int) {
        val shown = view as? LibraryView.Chunks ?: return
        openChunks(shown.material, shown.role, offset)
    }

    suspend fun filterRole(role: String?) {
        val shown = view as? LibraryView.Chunks ?: return
        openChunks(shown.material, role, 0)
    }

    /** Corrects the role and/or the start of a unit of a chunk; the message says why it was refused. */
    suspend fun label(chunkId: Int, role: ChunkRole?, startsUnit: Boolean?): String? {
        val result = core.library.setChunkLabel(ChunkLabelInput(workspaceId, chunkId, role, startsUnit))
        return when (result) {
            is Result.Fail -> result.message()

            is Result.Ok -> {
                val shown = view as? LibraryView.Chunks
                if (shown != null) {
                    openChunks(shown.material, shown.role, page?.offset ?: 0)
                    (view as? LibraryView.Chunks)?.let { view = it.copy(focus = shown.focus) }
                }
                null
            }
        }
    }

    suspend fun search() {
        val text = query.trim()
        if (text.isEmpty()) return
        val filter = narrowing.filter
        val input = SearchInput(workspaceId, text, tags = filter.tags.toList())
        when (val result = core.library.search(input)) {
            is Result.Ok -> {
                hits = result.data.hits
                view = LibraryView.Results(text, narrowing.description())
                error = null
            }

            is Result.Fail -> error = result.error.message
        }
    }

    /** The page of the PDF that holds a search hit; `null` when there is no PDF of it to see here. */
    fun pdfOf(hit: SearchHit): ReaderTarget? {
        val material = materials.firstOrNull { it.id == hit.materialId }?.takeIf { it.kind == "pdf" } ?: return null
        return hit.page?.takeIf { material.id !in missing }?.let { ReaderTarget(material.id, it, hit.text) }
    }

    /** Reading the text of a material counts as reading it. */
    suspend fun touched(materialId: Int) {
        core.time.activity(TimeActivityInput(workspaceId, ActivitySource.READING, materialId = materialId))
    }

    /** The text of a material went off the screen. */
    suspend fun leave(materialId: Int) {
        core.time.leave(TimeLeaveInput(workspaceId, ActivitySource.READING, materialId))
    }

    /** Shows the chunks of a material around one passage, as when a search, the chat or a card points at it. */
    suspend fun openSource(target: ChunkTarget) {
        if (!loaded) load()
        val material = materials.firstOrNull { it.id == target.materialId }
        if (material == null) {
            error = "O material citado não existe mais."
        } else {
            openChunks(material, chunkId = target.chunkId ?: chunkHolding(target))
        }
    }

    /** The chunk of the page that holds the quote, or else the first one of the page. */
    private suspend fun chunkHolding(target: ChunkTarget): Int? {
        val quote = words(target.quote.orEmpty())
        var offset: Int? = 0
        var onPage: Int? = null
        while (offset != null) {
            val input = ChunksInput(workspaceId, target.materialId, offset = offset, limit = CHUNKS_PER_READ)
            val read = (core.library.chunks(input) as? Result.Ok)?.data ?: break
            val here = read.chunks.filter { it.page == target.page }
            here.firstOrNull { quote in words(it.text) }?.let { return it.id }
            onPage = onPage ?: here.firstOrNull()?.id
            offset = read.nextOffset
        }
        return onPage
    }

    private fun words(text: String) = text.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

    fun back() {
        view = LibraryView.Materials
        page = null
    }
}
