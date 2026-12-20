/*
 * Filename: BibliotecaModel.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.ChunkLabelInput
import com.luk3rr.mind.core.contract.ChunkPage
import com.luk3rr.mind.core.contract.ChunkRole
import com.luk3rr.mind.core.contract.ChunksInput
import com.luk3rr.mind.core.contract.FolderChoice
import com.luk3rr.mind.core.contract.FolderCreateInput
import com.luk3rr.mind.core.contract.FolderDeleteInput
import com.luk3rr.mind.core.contract.FolderRenameInput
import com.luk3rr.mind.core.contract.ImageStats
import com.luk3rr.mind.core.contract.ImageSweepInput
import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialMoveInput
import com.luk3rr.mind.core.contract.MaterialRenameInput
import com.luk3rr.mind.core.contract.MaterialSubjectInput
import com.luk3rr.mind.core.contract.MaterialTagsInput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SearchHit
import com.luk3rr.mind.core.contract.SearchInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.ingestion.MaterialFile
import com.luk3rr.mind.core.sync.FileStage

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

    /** The chunks of a material; [role] is a role name, `none` or `null` for all. */
    data class Chunks(val material: MaterialView, val role: String?) : LibraryView

    /** The hits of a search; [within] says which folder and tags narrowed it, empty when it looked everywhere. */
    data class Results(val query: String, val within: String = "") : LibraryView
}

private fun MaterialView.beingRead() = status == "queued" || status == "importing"

/** What the person is told when a change is refused: the fields' messages, else the general one. */
private fun Result.Fail.message(): String = error.fields?.joinToString(" ") { it.message } ?: error.message

private const val MATERIALS_PER_PAGE = 10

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
    val materialsPosition = ListPosition(MATERIALS_PER_PAGE)
    var order by mutableStateOf(MaterialOrder.RECENT)
        private set

    /** The folders and tags, and which of them narrow the list. */
    val narrowing = MaterialFilterState()

    /** The materials the person marked to move or tag. */
    var selected: Set<Int> by mutableStateOf(emptySet())
        private set

    /** The materials in the order the person asked for. */
    val orderedMaterials: List<MaterialView> get() = order.sort(materials)

    /** The ordered materials that pass the folder and the tags chosen. */
    val visibleMaterials: List<MaterialView> get() = narrowing.apply(orderedMaterials)

    fun toggleSelected(id: Int) {
        selected = if (id in selected) selected - id else selected + id
    }

    fun clearSelection() {
        selected = emptySet()
    }

    /** Narrows the list to a folder (`null` is all of them) and goes back to its first page. */
    fun chooseFolder(choice: FolderChoice?) {
        narrowing.chooseFolder(choice)
        materialsPosition.go(1)
    }

    fun toggleTag(tag: String) {
        narrowing.toggleTag(tag)
        materialsPosition.go(1)
    }

    fun clearFilter() {
        narrowing.clear()
        materialsPosition.go(1)
    }

    /** Searches the same text again, without the folder and the tags. */
    suspend fun searchEverywhere() {
        clearFilter()
        search()
    }

    /** A material added while a folder is chosen goes into it; a refusal leaves it in no folder, as it came. */
    private suspend fun intoChosenFolder(ids: List<Int>) {
        val folder = narrowing.filter.folder?.takeUnless { it.none }?.folderId ?: return
        if (ids.isNotEmpty()) core.folders.move(MaterialMoveInput(workspaceId, ids, folder))
    }

    /** Takes what the library answered as the list now. */
    private fun adopt(list: MaterialList) {
        materials = list.materials
        narrowing.update(list)
        selected = selected.filter { id -> list.materials.any { it.id == id } }.toSet()
    }

    /** Makes a folder; the message says why it was refused, `null` when it was made. */
    suspend fun createFolder(name: String): String? = folderChange {
        core.folders.create(FolderCreateInput(workspaceId, name))
    }

    suspend fun renameFolder(id: Int, name: String): String? = folderChange {
        core.folders.rename(FolderRenameInput(workspaceId, id, name))
    }

    /** Deletes a folder; its materials go back to no folder, and the filter leaves it. */
    suspend fun deleteFolder(id: Int): String? = folderChange {
        core.folders.delete(FolderDeleteInput(workspaceId, id))
    }

    /** Moves the [ids] to a folder, to a new one named [newName] or, with neither, out of any. */
    suspend fun move(ids: Collection<Int>, folderId: Int?, newName: String? = null): String? =
        when (val result = core.folders.move(MaterialMoveInput(workspaceId, ids.toList(), folderId, newName))) {
            is Result.Ok -> {
                adopt(result.data)
                clearSelection()
                null
            }

            is Result.Fail -> result.message()
        }

    /** Adds and takes away tags of the [ids]; the message says why it was refused. */
    suspend fun changeTags(ids: Collection<Int>, add: List<String>, remove: List<String>): String? =
        when (val result = core.folders.changeTags(MaterialTagsInput(workspaceId, ids.toList(), add, remove))) {
            is Result.Ok -> {
                adopt(result.data)
                null
            }

            is Result.Fail -> result.message()
        }

    private suspend fun <T> folderChange(block: suspend () -> Result<T>): String? = when (val result = block()) {
        is Result.Fail -> result.message()

        is Result.Ok -> {
            load()
            null
        }
    }

    /** Goes to the next order and back to the first page. */
    fun nextOrder() {
        order = MaterialOrder.entries[(order.ordinal + 1) % MaterialOrder.entries.size]
        materialsPosition.go(1)
    }
    var error: String? by mutableStateOf(null)
        private set
    var view: LibraryView by mutableStateOf(LibraryView.Materials)
        private set
    var page: ChunkPage? by mutableStateOf(null)
        private set
    var hits: List<SearchHit> by mutableStateOf(emptyList())
        private set
    var query by mutableStateOf("")

    /** What the pictures of the workspace take, or `null` before it is counted. */
    var imageStats: ImageStats? by mutableStateOf(null)
        private set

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
            intoChosenFolder(listOf(result.data.id))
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
                intoChosenFolder(result.data.materials.map { it.id })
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

    /** What the last cleaning of pictures did, to tell the person. */
    var sweepNotice: String? by mutableStateOf(null)
        private set

    suspend fun loadImageStats() {
        when (val result = core.images.stats(WorkspaceOnlyInput(workspaceId))) {
            is Result.Ok -> imageStats = result.data
            is Result.Fail -> error = result.error.message
        }
    }

    /** Removes every picture that no item points to. */
    suspend fun sweepImages() {
        when (val result = core.images.sweep(ImageSweepInput(workspaceId, now = true))) {
            is Result.Ok -> {
                sweepNotice = if (result.data.removed == 0) {
                    "Nenhuma imagem sem uso."
                } else {
                    "${result.data.removed} imagens removidas, ${megabytes(result.data.freedBytes)} liberados."
                }
                loadImageStats()
            }

            is Result.Fail -> error = result.error.message
        }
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
                view = LibraryView.Chunks(result.data.material, role)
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
                if (shown != null) openChunks(shown.material, shown.role, page?.offset ?: 0)
                null
            }
        }
    }

    suspend fun search() {
        val text = query.trim()
        if (text.isEmpty()) return
        val filter = narrowing.filter
        val input = SearchInput(workspaceId, text, folder = filter.folder, tags = filter.tags.toList())
        when (val result = core.library.search(input)) {
            is Result.Ok -> {
                hits = result.data.hits
                view = LibraryView.Results(text, narrowing.description())
                error = null
            }

            is Result.Fail -> error = result.error.message
        }
    }

    /** Opens the chunk of a search hit in its material, on the page that holds it. */
    suspend fun openHit(hit: SearchHit) {
        val material = materials.firstOrNull { it.id == hit.materialId } ?: return
        openChunks(material, null, 0, hit.chunkId)
    }

    /** Shows the chunks of a material around one of them, as when the chat cites it. */
    suspend fun openSource(materialId: Int, chunkId: Int) {
        if (!loaded) load()
        val material = materials.firstOrNull { it.id == materialId }
        if (material == null) {
            error = "O material citado não existe mais."
        } else {
            openChunks(material, null, 0, chunkId)
        }
    }

    fun back() {
        view = LibraryView.Materials
        page = null
    }
}
