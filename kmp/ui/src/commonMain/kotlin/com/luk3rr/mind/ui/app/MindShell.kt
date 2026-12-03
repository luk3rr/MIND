/*
 * Filename: MindShell.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.time.runTicker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** From this width on the menu is a rail at the side (a desktop window); below it, a bar at the bottom (a tablet). */
val WIDE_LAYOUT: Dp = 840.dp

const val NAV_RAIL_TAG: String = "nav-rail"
const val NAV_BAR_TAG: String = "nav-bar"

/** The menu and the screen that is showing, in the layout that fits the width. */
@Composable
fun MindShell(
    model: AppModel,
    workspace: WorkspaceInfo,
    nowMs: () -> Long,
    tzOffset: (Long) -> Int,
    keyboardHints: Boolean = true,
    scanQr: (suspend () -> String?)? = null,
) {
    val core = checkNotNull(model.core)
    var section by rememberSaveable { mutableStateOf(Section.HOJE) }
    // The models live outside the layout, so resizing the window (side menu or bottom menu) keeps the session.
    val sync = model.sync
    val models = remember(workspace.id, sync) { ShellModels(core, workspace.id, nowMs, sync) }
    val sections = Section.entries.filter { it != Section.DISPOSITIVOS || sync != null }
    val scope = rememberCoroutineScope()
    PauseTimerWhenFocusIsLost(core, workspace.id, enabled = !model.readOnly)
    // While the app may write, the timer looks for idleness and saves the open interval every few seconds.
    LaunchedEffect(model.readOnly, workspace.id) {
        if (!model.readOnly) core.time.runTicker(workspace.id)
    }
    val pictures = remember(core, workspace.id) { PictureLoader(core, workspace.id) }
    val content: @Composable (Modifier) -> Unit = { modifier ->
        val openReader: ((ReaderTarget) -> Unit)? = remember(models) { models::openReader.takeIf { models.readsPdf } }
        CompositionLocalProvider(LocalPictures provides pictures, LocalPdfReader provides openReader) {
            Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Banners(model)
                val reader = models.reader
                if (reader != null) {
                    ReaderScreen(reader, models.novoItem, !model.readOnly, keyboardHints, onBack = models::closeReader)
                } else {
                    WorkspaceSwitcher(model, scope)
                    SectionContent(section, {
                        section = it
                    }, models, canWrite = !model.readOnly, tzOffset, keyboardHints, scanQr, scope)
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= WIDE_LAYOUT) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail(Modifier.testTag(NAV_RAIL_TAG), header = { Text("MIND", Modifier.padding(12.dp)) }) {
                    sections.forEach { entry ->
                        NavigationRailItem(entry == section, {
                            models.closeSubScreens()
                            section = entry
                        }, icon = {}, label = { Text(entry.label) })
                    }
                }
                content(Modifier.weight(1f).padding(24.dp))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                content(Modifier.weight(1f).padding(16.dp))
                NavigationBar(Modifier.testTag(NAV_BAR_TAG)) {
                    sections.forEach { entry ->
                        NavigationBarItem(entry == section, {
                            models.closeSubScreens()
                            section = entry
                        }, icon = {}, label = { Text(entry.label) })
                    }
                }
            }
        }
    }
    if (model.askingToClaim) ClaimDialog(onConfirm = { scope.launch { model.claim() } }, onCancel = model::cancelClaim)
}

/** The screen of a section, with the sub-screen the section has open (pending feedback, pre-test). */
@Composable
private fun SectionContent(
    section: Section,
    onSection: (Section) -> Unit,
    models: ShellModels,
    canWrite: Boolean,
    tzOffset: (Long) -> Int,
    keyboardHints: Boolean,
    scanQr: (suspend () -> String?)?,
    longScope: CoroutineScope,
) {
    when (section) {
        Section.HOJE ->
            HojeScreen(models.today, onStudy = { onSection(Section.ESTUDAR) }, onPending = {
                models.openPending()
                onSection(Section.PRATICAR)
            }, sync = models.sync, tzOffset = tzOffset, onSync = { onSection(Section.DISPOSITIVOS) })

        Section.ESTUDAR ->
            EstudarScreen(models.study, tzOffset, keyboardHints, onBack = { onSection(Section.HOJE) })

        Section.PRATICAR -> PraticarSection(models, canWrite, keyboardHints)

        Section.CADERNO ->
            CadernoScreen(
                models.caderno,
                onRedo = {
                    models.praticar.enableRedo()
                    onSection(Section.PRATICAR)
                },
                onStudy = { onSection(Section.ESTUDAR) },
            )

        Section.BIBLIOTECA -> BibliotecaScreen(models.biblioteca, canWrite)

        Section.GERAR -> GerarSection(models, canWrite, onSection)

        Section.CHAT -> ChatSection(models, canWrite, onSection, longScope)

        Section.REVISAO -> RevisaoScreen(models.revisao, models.novoItem, models.importer, canWrite)

        Section.CONFIGURACOES -> ConfiguracoesScreen(models.configuracoes, canWrite)

        Section.TEMPO -> TempoScreen(models.time, models.nowMs, canWrite)

        Section.DISPOSITIVOS -> models.sync?.let { SyncContent(it, tzOffset, scanQr) }

        Section.ESTATISTICAS -> EstatisticasSection(models, onSection, canWrite, tzOffset)
    }
}

/** The statistics, or the pre-test of a material when that screen is open over them. */
@Composable
private fun EstatisticasSection(
    models: ShellModels,
    onSection: (Section) -> Unit,
    canWrite: Boolean,
    tzOffset: (Long) -> Int,
) {
    val pretest = models.pretest
    val material = models.pretestMaterial
    if (pretest != null && material != null) {
        PretestScreen(pretest, material.title, tzOffset, canWrite, onBack = models::closePretest)
    } else {
        EstatisticasScreen(models.stats, models.topics, canWrite, onPretest = models::openPretest) { topic ->
            models.gerar.train(topic.id)
            onSection(Section.GERAR)
        }
    }
}

/** The practice, or the pending feedback when that screen is open over it. */
@Composable
private fun PraticarSection(models: ShellModels, canWrite: Boolean, keyboardHints: Boolean) {
    models.pendente?.let { PendenteScreen(it, canWrite, onBack = models::closePending) }
        ?: PraticarScreen(models.praticar, keyboardHints, canWrite, onPending = models::openPending)
}

/** The generation screen; reviewing a generation opens it in the Review section. */
@Composable
private fun GerarSection(models: ShellModels, canWrite: Boolean, onSection: (Section) -> Unit) {
    val scope = rememberCoroutineScope()
    GerarScreen(models.gerar, canWrite, onLibrary = { onSection(Section.BIBLIOTECA) }) { run ->
        scope.launch {
            models.revisao.open(run)
            onSection(Section.REVISAO)
        }
    }
}

/** The chat; a cited source opens in the library. */
@Composable
private fun ChatSection(models: ShellModels, canWrite: Boolean, onSection: (Section) -> Unit, scope: CoroutineScope) {
    ChatScreen(models.chat, canWrite, scope) { citation ->
        scope.launch {
            models.biblioteca.openSource(citation.materialId, citation.chunkId)
            onSection(Section.BIBLIOTECA)
        }
    }
}

/** The screen of synchronization that is open. */
@Composable
internal fun SyncContent(sync: SyncModel, tzOffset: (Long) -> Int, scanQr: (suspend () -> String?)?) {
    when (val view = sync.view) {
        SyncView.Devices -> DispositivosScreen(sync, tzOffset, canScan = scanQr != null)
        SyncView.Pair -> PairScreen(sync, scanQr)
        is SyncView.Conflict -> ConflictScreen(sync, view.conflict, tzOffset)
    }
}

/** A way back to the list of workspaces, to open another one or to make, rename and delete workspaces. */
@Composable
private fun WorkspaceSwitcher(model: AppModel, scope: CoroutineScope) {
    TextButton({ scope.launch { model.backToWorkspaces() } }, Modifier.testTag("back-to-workspaces")) {
        Text("‹ Workspaces")
    }
}

/** The notices that explain why the app cannot write, and how to fix it when the person can. */
@Composable
private fun Banners(model: AppModel) {
    model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
    if (model.writerActive) {
        Notice(
            "Outro app parece estar usando esta pasta. O MIND novo só lê para não estragar os dados.",
            MaterialTheme.colorScheme.error,
        )
    } else if (model.readOnly) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(model.readOnlyHint, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = model::askToClaim, modifier = Modifier.testTag("claim-open")) {
                Text("Usar esta pasta como minha cópia")
            }
        }
    }
}

@Composable
internal fun Notice(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.fillMaxWidth()
            .border(1.dp, color, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        color = color,
    )
}

/** Asks before the app starts writing in the folder: it must be a copy, never the data of the app in use. */
@Composable
fun ClaimDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Usar esta pasta como minha cópia?") },
        text = {
            Text(
                "O app passará a gravar nesta pasta: suas revisões e o tempo de estudo. " +
                    "Use uma cópia dos seus dados, nunca a pasta do MIND que você usa hoje.",
            )
        },
        confirmButton = {
            Button(onClick = onConfirm, modifier = Modifier.testTag("claim-confirm")) { Text("Usar esta pasta") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar") } },
    )
}
