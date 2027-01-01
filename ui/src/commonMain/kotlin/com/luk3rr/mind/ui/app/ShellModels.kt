/*
 * Filename: ShellModels.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

/**
 * The models of the screens of a workspace and which sub-screen each section shows. They live outside the layout, so
 * resizing the window (side menu or bottom menu) keeps the session and what was opened.
 */
class ShellModels(
    private val core: CoreApi,
    val workspaceId: Int,
    val nowMs: () -> Long,
    /** Synchronization with other devices; `null` while the folder is not the app's own copy. */
    val sync: SyncModel? = null,
    /** The planning of the data folder, which every workspace shares. */
    val planning: PlanningModel = PlanningModel(core.planning) {
        (core.listWorkspaces() as? Result.Ok)?.data?.workspaces.orEmpty()
    },
    /** How the person scrolls the PDFs, shared by every reader. */
    private val reading: ReadingMode = ReadingMode(),
    /** The filter of a study queue of this workspace, by the name of the screen. */
    filters: (String) -> FilterStore = { FilterStore() },
    /** Opens a material of this workspace in a tab of the reader. */
    private val openTab: (ReaderTarget) -> Unit = {},
    materialSorting: MaterialSorting = MaterialSorting(),
) {
    val today = TodayModel(core, workspaceId)
    val study = StudyRunModel(core, workspaceId, nowMs, filters("cards"))
    val praticar = PraticarModel(core, workspaceId, nowMs, filters("questions"))
    val time = TimeModel(core, workspaceId, nowMs)
    val stats = StatsModel(core, workspaceId)
    val caderno = CadernoModel(core, workspaceId)
    val biblioteca =
        BibliotecaModel(core, workspaceId, sync?.let { LibraryOriginals(it.api, workspaceId) }, materialSorting)
    val gerar = GerarModel(core, workspaceId)
    val chat = ChatModel(core, workspaceId)
    val revisao = RevisaoModel(core, workspaceId)
    val items = ItemsModel(core, workspaceId)
    val itemAssist = ItemAssist(core, workspaceId)
    val topicSource: suspend () -> List<TopicInfo> = {
        (core.topics.list(WorkspaceOnlyInput(workspaceId)) as? Result.Ok)?.data?.topics.orEmpty()
    }
    val novoItem = NovoItemModel(core, workspaceId)
    val configuracoes = ConfiguracoesModel(core)
    val setup = SetupFlow()
    val importer = ImportModel(core, workspaceId)
    val topics = TopicsModel(core, workspaceId)

    /** The pending feedback, while that screen is open over the Practice section. */
    var pendente: PendenteModel? by mutableStateOf(null)
        private set

    /** The pre-test and the material it is about, while that screen is open over the Statistics section. */
    var pretest: PretestModel? by mutableStateOf(null)
        private set
    var pretestTarget: PretestTarget? by mutableStateOf(null)
        private set

    /** The rounds left in the middle, by material, so they can be continued. */
    private val unfinished = mutableStateMapOf<Int, PretestModel>()

    /** The readers that are open in windows of their own. */
    val windows = ReaderWindows(core, workspaceId, reading, biblioteca::placed)

    /** Whether this device can show PDF files. */
    val readsPdf: Boolean get() = core.reader.available

    /** Opens a material in a tab, or brings its window forward when it has one. */
    fun openReader(target: ReaderTarget) {
        if (windows.has(target.materialId)) windows.show(target) else openTab(target)
    }

    fun openPending() {
        pendente = PendenteModel(core, workspaceId)
    }

    fun closePending() {
        pendente = null
    }

    fun openPretest(materialId: Int, title: String) {
        pretestTarget = PretestTarget(materialId, title)
        pretest = unfinished[materialId] ?: PretestModel(core, workspaceId, materialId, nowMs)
    }

    /** Whether a round of the pre-test of a material was left in the middle. */
    fun hasUnfinishedPretest(materialId: Int): Boolean = materialId in unfinished

    /** Choosing a section in the menu leaves whatever sub-screen was open over the one before. */
    fun closeSubScreens() {
        pendente = null
        setup.close()
        planning.closeBoard()
        sync?.back()
        biblioteca.back()
        gerar.stopTraining()
        revisao.back()
        importer.abandon()
        closePretest()
    }

    fun closePretest() {
        val open = pretest
        val target = pretestTarget
        if (open != null && target != null) {
            if (open.stage is PretestStage.Answering) {
                unfinished[target.materialId] = open
            } else {
                unfinished.remove(target.materialId)
            }
        }
        pretest = null
        pretestTarget = null
    }
}

/** The material whose pre-test is open. */
data class PretestTarget(val materialId: Int, val title: String)

/** The models live outside the layout, so resizing the window (side menu or bottom menu) keeps the session. */
@Composable
internal fun rememberShellModels(model: AppModel, workspace: WorkspaceInfo, nowMs: () -> Long): ShellModels {
    val core = checkNotNull(model.core)
    val sync = model.sync
    return remember(workspace.id, sync) {
        ShellModels(
            core,
            workspace.id,
            nowMs,
            sync,
            model.planning,
            model.readingMode,
            { screen -> model.filterStore(workspace.id, screen) },
            { target -> model.openMaterial(workspace, target) },
            model.materialSorting,
        ).also { models ->
            model.materialPlaced = { workspaceId, materialId, page ->
                if (workspaceId == models.workspaceId) models.biblioteca.placed(materialId, page)
            }
        }
    }
}
