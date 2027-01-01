/*
 * Filename: AppModel.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.PlanningApi
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceRenameInput
import com.luk3rr.mind.core.store.WRITER_ACTIVE
import com.luk3rr.mind.core.sync.ACERVO_SYNC_ID
import com.luk3rr.mind.core.sync.COLLECTIONS_SYNC_ID
import com.luk3rr.mind.core.sync.DataChanged
import com.luk3rr.mind.core.sync.SyncApi
import com.luk3rr.mind.core.sync.WORKSPACE_DELETED
import com.luk3rr.mind.ui.controls.PanelWidth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

private const val OPEN_PDFS = "openPdfs"

/** Where the person is: choosing a data folder, choosing a workspace, or inside one. */
sealed interface Stage {
    data object Folder : Stage

    data class Workspaces(val list: List<WorkspaceInfo>, val archived: List<WorkspaceInfo> = emptyList()) : Stage

    data class Inside(val workspace: WorkspaceInfo) : Stage
}

/** What the planning is while no folder is open. */
private object NoPlanningYet : PlanningApi

/** How many sections the back button remembers. */
private const val TRAIL_LIMIT = 32

private const val NOT_CLAIMED_HINT = "O MIND ainda não grava nesta pasta: por enquanto ele só lê."

/**
 * The state of the whole app: the data folder, the workspace that is open, and whether the app may write in the
 * folder. Writing needs the folder to be marked, which only happens after the person confirms.
 */
@Suppress("TooManyFunctions") // a state holder: one small function per thing the person can do
class AppModel(
    private val openCore: (String) -> CoreApi,
    defaultDataDir: String,
    /** Makes the synchronization of a data folder; `null` for a folder that is not the app's own copy. */
    private val openSync: ((String, CoreApi) -> SyncApi?)? = null,
    private val memory: SessionMemory? = null,
) {
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    var dataDir by mutableStateOf(defaultDataDir)
    var stage: Stage by mutableStateOf(Stage.Folder)
        private set
    var error: String? by mutableStateOf(null)
        private set

    /** Whether the notice about the missing AI provider was put off; it is back when the app is opened again. */
    var aiNoticeHidden by mutableStateOf(false)

    /** True while the folder has no marker (or another app holds it): the app reads and does not write. */
    var readOnly by mutableStateOf(true)
        private set
    var writerActive by mutableStateOf(false)
        private set
    var askingToClaim by mutableStateOf(false)
        private set

    /** The workspace of an earlier version that only opens after the claim being asked. */
    var claimToUpdate: WorkspaceInfo? by mutableStateOf(null)
        private set
    var core: CoreApi? = null
        private set

    /** The study planning of the open folder, above its workspaces. */
    var planning: PlanningModel = PlanningModel(NoPlanningYet)
        private set

    /** The collections of the open folder, which group its workspaces. */
    val collections = CollectionsModel { core?.collections }

    /** True while the screens of synchronization are open over the list of workspaces (no workspace needed). */
    var syncOpen by mutableStateOf(false)
        private set

    /** How the person scrolls the PDFs, kept between runs. */
    val readingMode = ReadingMode(memory)

    /** The order of the materials of every workspace. */
    val materialSorting = MaterialSorting(memory)

    /** How wide the panel of the collections is. */
    val collectionsWidth = PanelWidth(memory, "collections-panel-width")

    /** The windows of materials of the open workspace, for who asks whether the app has the focus. */
    var readerWindows: ReaderWindows? by mutableStateOf(null)

    /** Whether a window of the reader, of a material or of a book, has the focus. */
    val readerWindowFocused: Boolean
        get() = readerWindows?.anyFocused == true || acervo.windows.any { it.focused }

    /** The books of the device, above the workspaces; the same screen inside and outside a workspace. */
    val acervo =
        AcervoModel(
            {
                core
            },
            memory,
            { readingMode.continuous },
            transfers = { sync?.api?.files },
            pens = readingMode.pens,
            letters = readingMode.letters,
            panelWidth = readingMode.panelWidth,
        )

    /** The PDFs open in the reader, from books and materials of any workspace. */
    val pdfs = OpenPdfs()

    init {
        acervo.open = ::openBook
        acervo.workspace = { openWorkspaceId }
        acervo.detached = { uid -> pdfs.find(PdfKey.Book(uid))?.let { dropPdf(it) } }
    }

    /** The folder whose list of open PDFs is loaded, under which it is remembered. */
    private var pdfsOf: String? by mutableStateOf(null)

    /** What to remember of the open PDFs, as the name of the preference and its text. */
    fun pdfsToRemember(): Pair<String, String>? = pdfsOf?.let { "$OPEN_PDFS#$it" to pdfs.encode() }

    fun rememberPdfs(entry: Pair<String, String>) {
        memory?.savePreference(entry.first, entry.second)
    }

    /** Whether the person is inside the workspace [workspaceId]. */
    internal fun isInside(workspaceId: Int): Boolean = openWorkspaceId == workspaceId

    /** The id of the workspace the person is inside, if any. */
    private val openWorkspaceId: Int? get() = (stage as? Stage.Inside)?.workspace?.id

    /** A passage a mention asked for, shown by the screens of its workspace once they are there. */
    var pendingChunks: ChunkTarget? by mutableStateOf(null)

    internal fun openBook(book: BookView) = openBook(book.uid, book.title)

    /** Opens a book in its tab, or its window when it has one; [page] is only visited. */
    internal fun openBook(uid: String, title: String, page: Int? = null) {
        if (acervo.raiseWindow(uid, page)) return
        val tab = pdfs.tab(PdfKey.Book(uid), "Acervo", title)
        showHere(tab)
        visit(tab, page)
    }

    private fun visit(pdf: OpenPdf, page: Int?) {
        if (page != null) pdf.session?.model?.visit(page)
    }

    /** Set by the screens of the open workspace, to hear of the pages remembered by the tabs of the reader. */
    var materialPlaced: (workspaceId: Int, materialId: Int, page: Int) -> Unit = { _, _, _ -> }

    /** Opens a material of the open workspace [workspace] in a tab; a page asked for is read anew. */
    fun openMaterial(workspace: WorkspaceInfo, target: ReaderTarget) {
        val key = PdfKey.Material(workspace.id, target.materialId)
        showHere(pdfs.tab(key, workspace.name, "PDF"), target.takeIf { it.page != null })
    }

    private fun showHere(pdf: OpenPdf, asked: ReaderTarget? = null) {
        if (pdfs.visible !== pdf || asked != null) leavePdf()
        if (pdf.session == null || asked != null) pdf.session = sessionOf(pdf, asked) ?: return
        pdfs.show(pdf)
    }

    private fun sessionOf(pdf: OpenPdf, asked: ReaderTarget?): PdfSession? {
        val api = core ?: return null
        return when (val key = pdf.key) {
            is PdfKey.Book -> acervo.sessionOf(key.uid)

            is PdfKey.Material -> {
                val mode = ReadingMode(initial = pdf.continuous ?: readingMode.continuous, general = readingMode)
                val source = MaterialSource(api, key.workspaceId, key.materialId) {
                    materialPlaced(key.workspaceId, key.materialId, it)
                }
                val model = ReaderModel(
                    api,
                    key.workspaceId,
                    asked ?: ReaderTarget(key.materialId),
                    mode,
                    source,
                    leftZoom = pdf.zoom,
                )
                PdfSession(model, NovoItemModel(api, key.workspaceId))
            }
        }
    }

    /**
     * Shows a tab, entering the workspace of its material when the person is somewhere else; [page] is only visited.
     */
    suspend fun selectPdf(pdf: OpenPdf, page: Int? = null) {
        val key = pdf.key
        if (key is PdfKey.Material && openWorkspaceId != key.workspaceId) {
            val listed = (core?.listWorkspaces() as? Result.Ok)?.data?.all() ?: return
            val workspace = listed.firstOrNull { it.id == key.workspaceId } ?: return dropPdf(pdf)
            open(workspace)
            // It did not open: it is asking to be claimed first.
            if (openWorkspaceId != key.workspaceId) return
            goTo(Section.BIBLIOTECA)
        }
        showHere(pdf)
        visit(pdf, page)
    }

    /** The tab [by] places away; with the reader out of sight, brings back the one that was there. */
    suspend fun stepPdf(by: Int) {
        val next = if (pdfs.visible == null) pdfs.current ?: pdfs.tabs.firstOrNull() else pdfs.after(by)
        next?.let { selectPdf(it) }
    }

    /** Puts the reader out of sight; the tabs stay. */
    fun hidePdf() {
        leavePdf()
        pdfs.hide()
    }

    /** Remembers where the person was in the PDF that is leaving the screen. */
    private fun leavePdf() {
        val pdf = pdfs.visible ?: return
        val session = pdf.session ?: return
        session.novo.close()
        when {
            pdf.key is PdfKey.Book -> acervo.keep(session.model)
            !readOnly -> background.launch { session.model.savePosition() }
        }
    }

    suspend fun closePdf(pdf: OpenPdf) {
        if (pdfs.visible === pdf) leavePdf()
        val session = pdf.session
        if (pdf.key is PdfKey.Book && session != null) acervo.release(session.model)
        pdfs.remove(pdf)?.let { selectPdf(it) }
    }

    suspend fun closeAllPdfs() {
        hidePdf()
        pdfs.tabs.toList().forEach { closePdf(it) }
    }

    /** Takes a tab out without touching its file, which something else shows now. */
    private fun dropPdf(pdf: OpenPdf) {
        val next = pdfs.remove(pdf) ?: return
        if (next.key is PdfKey.Book) showHere(next) else pdfs.hide()
    }

    /** The PDF went to a window of its own. */
    suspend fun movedToWindow(pdf: OpenPdf) {
        pdfs.remove(pdf)?.let { selectPdf(it) }
    }

    /** True while the Acervo is open over the list of workspaces (no workspace needed). */
    var acervoOpen by mutableStateOf(false)
        private set

    fun openAcervo() {
        acervoOpen = acervo.available
    }

    fun closeAcervo() {
        acervoOpen = false
        acervo.leave()
    }

    /** Where the filter of a study queue of the open folder is remembered. */
    fun filterStore(workspaceId: Int, screen: String): FilterStore =
        FilterStore(memory, "$dataDir#$workspaceId#$screen")

    fun openDevices() {
        connecting.clearNotice()
        syncOpen = sync != null
    }

    /** Whether the platform can synchronize, so that a new installation may offer to get another device's data. */
    val canSync: Boolean get() = openSync != null

    /** Getting the data of another device into this one, which may have no workspace yet. */
    val connecting = FirstConnect(memory, background) { backToWorkspaces() }

    /** Opens the screen that pairs this new device; on an empty folder, it makes the folder the app's own first. */
    suspend fun connectDevice() {
        if (emptyFolder) startFolder()
        val model = sync ?: return
        model.onConnected = { device ->
            syncOpen = false
            connecting.connected(model, device)
        }
        syncOpen = true
        connecting.open(model, dataDir)
    }

    fun closeDevices() {
        sync?.takeIf { it.view == SyncView.Connect }?.let { model ->
            background.launch { connecting.settle(model.api, dataDir) }
        }
        syncOpen = false
        acervoOpen = false
        sync?.back()
    }

    /** The screens of synchronization, once the folder is the app's own copy and the platform can synchronize. */
    var sync: SyncModel? by mutableStateOf(null)
        private set

    /** Goes up when another device changed what the open workspace shows; see [LocalDataRevision]. */
    var revision by mutableStateOf(0)
        private set
    private var watching: Job? = null
    private var lastBump = TimeSource.Monotonic.markNow() - (REFRESH_GAP_MS * 2).milliseconds
    private var bumpScheduled = false

    private fun watch(api: SyncApi) {
        watching?.cancel()
        watching = background.launch {
            api.dataChanged.collect { change ->
                if (change.syncId == ACERVO_SYNC_ID || "ink" in change.entities) readingMode.pens.arrived()
                val open = (stage as? Stage.Inside)?.workspace?.id
                if (change.syncId == ACERVO_SYNC_ID) {
                    acervo.refresh()
                    return@collect
                }
                if (change.syncId == COLLECTIONS_SYNC_ID) collections.refresh()
                if (workspacesChanged(change, open)) {
                    if (WORKSPACE_DELETED in change.entities) {
                        backupNotice = "Um workspace foi apagado em outro aparelho e aqui também. " +
                            "O backup dele ficou na pasta deleted-workspaces/ dos dados."
                    }
                    backToWorkspaces()
                } else if (change.workspaceId == null || change.workspaceId == open) {
                    if ("meta" in change.entities) refreshOpenName()
                    bump()
                }
            }
        }
    }

    /**
     * Whether [change] adds a workspace to the list on screen, may have renamed or archived one, or deletes one that
     * is listed or [open]: the list is read again (and the deleted workspace left).
     */
    private fun workspacesChanged(change: DataChanged, open: Int?): Boolean {
        val id = change.workspaceId ?: return false
        val deleted = WORKSPACE_DELETED in change.entities
        val listed = (stage as? Stage.Workspaces)?.list ?: return deleted && id == open
        return deleted || "meta" in change.entities || listed.none { it.id == id }
    }

    /** Something outside the screens (an AI client of the MCP server) changed the data: the screens read it again. */
    suspend fun dataChangedOutside() {
        if (stage is Stage.Workspaces) backToWorkspaces() else refreshOpenName()
        bump()
    }

    /** The open workspace may have been renamed from outside the screens. */
    private suspend fun refreshOpenName() {
        val open = (stage as? Stage.Inside)?.workspace ?: return
        val listed = (core?.listWorkspaces() as? Result.Ok)?.data?.all().orEmpty()
        listed.firstOrNull { it.id == open.id && it.name != open.name }?.let { stage = Stage.Inside(it) }
    }

    /** At once when it has been quiet, and at most once per [REFRESH_GAP_MS] otherwise. */
    private suspend fun bump() {
        val wait = REFRESH_GAP_MS - lastBump.elapsedNow().inWholeMilliseconds
        if (wait > 0) {
            if (bumpScheduled) return
            bumpScheduled = true
            delay(wait)
            bumpScheduled = false
        }
        lastBump = TimeSource.Monotonic.markNow()
        revision++
    }

    /** The hint shown on the banner while the folder is not the app's own copy. */
    val readOnlyHint: String get() = NOT_CLAIMED_HINT

    /** Set when the folder was opened from its form, which the welcome of an empty folder can then go back to. */
    var openedByHand by mutableStateOf(false)

    /** Back from the welcome of an empty folder to the choice of the folder. */
    fun chooseAnotherFolder() {
        emptyDir = null
    }

    suspend fun openFolder() {
        close()
        error = null
        cancelClaim()
        val api = openCore(dataDir)
        core = api
        acervo.attach()
        planning = PlanningModel(api.planning, api.mentions, memory) {
            (api.listWorkspaces() as? Result.Ok)?.data?.workspaces.orEmpty()
        }
        emptyDir = dataDir.takeIf { api.dataFolder.isEmpty() }
        if (emptyDir != null) return
        pdfs.restore(memory?.preference("$OPEN_PDFS#$dataDir").orEmpty())
        pdfsOf = dataDir
        startSync(api)
        when (val result = api.listWorkspaces()) {
            is Result.Ok -> {
                collections.refresh()
                forgetPdfsOfGoneWorkspaces(result.data.all())
                show(Stage.Workspaces(result.data.workspaces, result.data.archived))
            }

            is Result.Fail -> error = result.error.message
        }
    }

    /** Goes back to where the person was in the last run: the folder, the workspace and the section. */
    suspend fun resume() {
        if (memory == null) return
        val last = memory.load() ?: return welcomeIfNew()
        dataDir = last.dataDir
        openFolder()
        val list = (stage as? Stage.Workspaces)?.list ?: return
        val workspace = list.firstOrNull { it.id == last.workspaceId } ?: return
        open(workspace)
        if (stage is Stage.Inside) goTo(last.section)
    }

    /** The first run of an installation: an empty data folder goes to the welcome, with nothing written in it. */
    private suspend fun welcomeIfNew() {
        val probe = openCore(dataDir)
        val empty = probe.dataFolder.isEmpty()
        (probe as? AutoCloseable)?.close()
        if (empty) openFolder()
    }

    /** The section of the open workspace. */
    var section by mutableStateOf(Section.HOJE)
        private set

    /** The sections visited before the one showing, oldest first: the back button walks them again. */
    private val trail = mutableStateListOf<Section>()

    /** Whether the back button has a section to go back to. */
    val hasPreviousSection: Boolean get() = trail.isNotEmpty() || section != Section.HOJE

    fun goTo(entry: Section) {
        hidePdf()
        if (entry != section) {
            trail.remove(entry)
            trail.add(section)
            if (trail.size > TRAIL_LIMIT) trail.removeAt(0)
        }
        section = entry
        remember()
    }

    /** Goes back to the section seen before, or to Today when the way back is empty; `false` when already there. */
    fun previousSection(): Boolean {
        if (!hasPreviousSection) return false
        hidePdf()
        section = trail.removeLastOrNull() ?: Section.HOJE
        remember()
        return true
    }

    private fun show(next: Stage) {
        stage = next
        remember()
    }

    private fun remember() {
        val workspace = (stage as? Stage.Inside)?.workspace
        memory?.save(LastPlace(dataDir, workspace?.id, section))
    }

    private var emptyDir: String? by mutableStateOf(null)

    /** The folder just opened has nothing in it, and is still the one typed: the person may start from zero there. */
    val emptyFolder: Boolean get() = emptyDir == dataDir

    /** The person asked to start from zero in the empty folder. */
    suspend fun startFolder() {
        val api = core?.takeIf { emptyFolder } ?: return
        when (val result = api.dataFolder.start()) {
            is Result.Ok -> openFolder()
            is Result.Fail -> error = result.error.message
        }
    }

    suspend fun open(workspace: WorkspaceInfo) {
        val api = core ?: return
        when (val opened = api.openWorkspace(workspace.id)) {
            is Result.Fail ->
                if (api.needsClaimToOpen(workspace.id)) {
                    error = null
                    claimToUpdate = workspace
                    askingToClaim = true
                } else {
                    error = opened.error.message
                }

            is Result.Ok -> enter(workspace, opened.data.readOnly, WRITER_ACTIVE in opened.warnings)
        }
    }

    private fun enter(workspace: WorkspaceInfo, onlyReads: Boolean, locked: Boolean) {
        hidePdf()
        connecting.clearNotice()
        error = null
        readOnly = onlyReads
        writerActive = locked
        section = Section.HOJE
        trail.clear()
        show(Stage.Inside(workspace))
    }

    /** Goes to the workspace a subject of the planning leads to; [openId] is the one already open. */
    suspend fun openLinked(workspaceId: Int, openId: Int) {
        if (workspaceId == openId) return goTo(Section.HOJE)
        val listed = (core?.listWorkspaces() as? Result.Ok)?.data?.all().orEmpty()
        listed.firstOrNull { it.id == workspaceId }?.let { open(it) }
    }

    /** The person asked the app to write in the folder; it asks for confirmation first. */
    fun askToClaim() {
        askingToClaim = true
    }

    fun cancelClaim() {
        askingToClaim = false
        claimToUpdate = null
    }

    /** The person confirmed: the folder is marked and the workspace reopens, or opens, for writing. */
    suspend fun claim() {
        val toUpdate = claimToUpdate
        cancelClaim()
        val api = core ?: return
        val id = toUpdate?.id ?: (stage as? Stage.Inside)?.workspace?.id ?: return
        when (val result = api.claimDataFolder(id)) {
            is Result.Ok -> {
                val locked = WRITER_ACTIVE in result.warnings
                if (toUpdate != null) {
                    enter(toUpdate, result.data.readOnly, locked)
                } else {
                    error = null
                    readOnly = result.data.readOnly
                    writerActive = locked
                }
                startSync(api)
            }

            is Result.Fail -> error = result.error.message
        }
    }

    /** Back to the list of workspaces, read again, from inside one. */
    suspend fun backToWorkspaces() {
        val api = core ?: return
        when (val result = api.listWorkspaces()) {
            is Result.Ok -> {
                collections.refresh()
                if (stage is Stage.Inside) hidePdf()
                forgetPdfsOfGoneWorkspaces(result.data.all())
                show(Stage.Workspaces(result.data.workspaces, result.data.archived))
            }

            is Result.Fail -> error = result.error.message
        }
    }

    private fun forgetPdfsOfGoneWorkspaces(listed: List<WorkspaceInfo>) {
        val ids = listed.map { it.id }.toSet()
        pdfs.tabs.filter { (it.key as? PdfKey.Material)?.workspaceId?.let { id -> id !in ids } == true }
            .forEach { pdfs.remove(it) }
    }

    /** Makes a workspace; the message explains why it was refused, `null` when it was made. */
    suspend fun createWorkspace(name: String): String? = changeWorkspaces {
        it.workspaces.create(WorkspaceCreateInput(name))
    }

    suspend fun renameWorkspace(id: Int, name: String): String? = changeWorkspaces {
        it.workspaces.rename(WorkspaceRenameInput(id, name))
    }

    suspend fun deleteWorkspace(id: Int): String? = changeWorkspaces { it.workspaces.delete(WorkspaceDeleteInput(id)) }

    suspend fun archiveWorkspace(id: Int): String? = changeWorkspaces { it.workspaces.archive(id) }

    suspend fun restoreWorkspace(id: Int): String? = changeWorkspaces { it.workspaces.restore(id) }

    /** What the last backup or restore did, to tell the person on the list of workspaces. */
    var backupNotice: String? by mutableStateOf(null)
        private set

    /** Writes the backup of a workspace where the person says through [save]; the message says why it failed. */
    suspend fun exportBackup(id: Int, save: BackupSaver): String? {
        val api = core ?: return null
        val name = (api.backup.fileName(id) as? Result.Ok)?.data ?: return "Este workspace não existe mais."
        var failure: String? = null
        val saved = save(name) { sink ->
            (api.backup.export(id, sink) as? Result.Fail)?.let { failure = it.error.message }
        }
        backupNotice = if (saved && failure == null) "Backup salvo." else null
        return failure
    }

    /** Makes a workspace from the backup the person chose through [choose]; the message says why it failed. */
    suspend fun importBackup(choose: BackupChooser): String? {
        val api = core ?: return null
        val source = choose() ?: return null
        val result = source.use { api.backup.import(it) }
        return when (result) {
            is Result.Fail -> result.error.message

            is Result.Ok -> {
                backupNotice = "Workspace \"${result.data.name}\" importado."
                backToWorkspaces()
                null
            }
        }
    }

    private suspend fun <T> changeWorkspaces(change: suspend (CoreApi) -> Result<T>): String? {
        val api = core ?: return null
        return when (val result = change(api)) {
            is Result.Fail -> result.error.fields?.joinToString(" ") { it.message } ?: result.error.message

            is Result.Ok -> {
                backToWorkspaces()
                null
            }
        }
    }

    /** Back to the choice of the data folder. */
    fun leave() {
        connecting.clearNotice()
        close()
        stage = Stage.Folder
        error = null
    }

    private suspend fun startSync(api: CoreApi) {
        if (sync == null) {
            sync = openSync?.invoke(dataDir, api)?.also {
                it.start()
                connecting.settle(it, dataDir)
                watch(it)
            }?.let(::SyncModel)
        }
    }

    fun close() {
        watching?.cancel()
        watching = null
        pdfsOf = null
        pdfs.clear()
        syncOpen = false
        sync?.api?.let { api -> background.launch { api.stop() } }
        sync = null
        (core as? AutoCloseable)?.close()
        core = null
    }
}
