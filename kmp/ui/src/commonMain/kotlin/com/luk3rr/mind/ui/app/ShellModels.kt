/*
 * Filename: ShellModels.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.MaterialStat
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

/**
 * The models of the screens of a workspace and which sub-screen each section shows. They live outside the layout, so
 * resizing the window (side menu or bottom menu) keeps the session and what was opened.
 */
class ShellModels(
    private val core: CoreApi,
    private val workspaceId: Int,
    val nowMs: () -> Long,
    /** Synchronization with other devices; `null` while the folder is not the app's own copy. */
    val sync: SyncModel? = null,
    /** The filter of a study queue of this workspace, by the name of the screen. */
    filters: (String) -> FilterStore = { FilterStore() },
) {
    val today = TodayModel(core, workspaceId)
    val study = StudyRunModel(core, workspaceId, nowMs, filters("cards"))
    val praticar = PraticarModel(core, workspaceId, nowMs, filters("questions"))
    val time = TimeModel(core, workspaceId, nowMs)
    val stats = StatsModel(core, workspaceId)
    val caderno = CadernoModel(core, workspaceId)
    val biblioteca = BibliotecaModel(core, workspaceId)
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
    var pretestMaterial: MaterialStat? by mutableStateOf(null)
        private set

    /** The reader of a PDF, while it is open over a section. */
    var reader: ReaderModel? by mutableStateOf(null)
        private set

    /** The readers that are open in windows of their own. */
    val windows = ReaderWindows(core, workspaceId)

    /** Whether this device can show PDF files. */
    val readsPdf: Boolean get() = core.reader.available

    fun openReader(target: ReaderTarget) {
        reader = ReaderModel(core, workspaceId, target)
    }

    fun closeReader() {
        if (reader != null) novoItem.close()
        reader = null
    }

    fun openPending() {
        pendente = PendenteModel(core, workspaceId)
    }

    fun closePending() {
        pendente = null
    }

    fun openPretest(material: MaterialStat) {
        pretestMaterial = material
        pretest = PretestModel(core, workspaceId, material.materialId, nowMs)
    }

    /** Choosing a section in the menu leaves whatever sub-screen was open over the one before. */
    fun closeSubScreens() {
        pendente = null
        setup.close()
        closeReader()
        sync?.back()
        biblioteca.back()
        gerar.stopTraining()
        revisao.back()
        importer.abandon()
        closePretest()
    }

    fun closePretest() {
        pretest = null
        pretestMaterial = null
    }
}
