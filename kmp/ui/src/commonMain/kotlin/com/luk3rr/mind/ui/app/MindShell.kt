/*
 * Filename: MindShell.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.listing.ItemFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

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
    // The models live outside the layout, so resizing the window (side menu or bottom menu) keeps the session.
    val sync = model.sync
    val models = remember(workspace.id, sync) {
        ShellModels(core, workspace.id, nowMs, sync) { screen -> model.filterStore(workspace.id, screen) }
    }
    val sections = Section.entries.filter { it != Section.DISPOSITIVOS || sync != null }
    // A section remembered from a run that could synchronize may not exist in this one.
    val section = model.section.takeIf { it in sections } ?: Section.HOJE
    val scope = rememberCoroutineScope()
    KeepTimer(core, workspace.id, enabled = !model.readOnly) { models.windows.anyFocused }
    val pictures = remember(core, workspace.id) { PictureLoader(core, workspace.id) }
    val choose = { next: Section ->
        models.closeSubScreens()
        model.goTo(next)
    }
    val content: @Composable (Modifier, Boolean) -> Unit = { modifier, wide ->
        ReaderEntries(pictures, models) {
            Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Banners(model)
                val reader = models.reader
                if (reader != null) {
                    ReaderScreen(reader, models.novoItem, !model.readOnly, keyboardHints, onBack = models::closeReader)
                } else if (models.setup.step != null) {
                    SetupScreen(models.configuracoes, models.setup) {
                        models.setup.close()
                        model.goTo(Section.HOJE)
                    }
                } else {
                    SetupBanner(models.configuracoes, !model.readOnly, models.setup::open)
                    // A wide window has both in the frame: the workspace in the side menu, the stopwatch in the bar.
                    if (!wide) {
                        BackToWorkspaces(model, scope)
                        if (section != Section.HOJE && section != Section.TEMPO) {
                            TimerStrip(core, workspace.id, enabled = !model.readOnly)
                        }
                    }
                    SectionTabs(sections, section, choose)
                    SectionContent(
                        section,
                        model::goTo,
                        models,
                        canWrite = !model.readOnly,
                        tzOffset,
                        keyboardHints,
                        scanQr,
                        scope,
                    )
                }
            }
        }
    }
    ShellFrame(section, choose, chromeOf(model, workspace, core, models), content)
    QuickSwitcher(
        MenuEntry.entries.flatMap { entry ->
            entry.tabs.map { it.section }
        }.filter { it in sections },
        choose,
    )
    DetachedReaders(models.windows, pictures, !model.readOnly, keyboardHints)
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
        Section.HOJE -> TodaySection(onSection, models, canWrite, tzOffset)

        Section.ESTUDAR ->
            EstudarScreen(models.study, tzOffset, keyboardHints, canWrite, onBack = { onSection(Section.HOJE) })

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

        Section.BIBLIOTECA ->
            BibliotecaScreen(
                models.biblioteca,
                canWrite,
                LibraryPretests(models::hasUnfinishedPretest) { id, title ->
                    models.openPretest(id, title)
                    onSection(Section.ESTATISTICAS)
                },
            )

        Section.GERAR -> GerarSection(models, canWrite, onSection)

        Section.CHAT -> ChatSection(models, canWrite, onSection, longScope)

        Section.REVISAO, Section.ITENS -> ItemsSections(section, models, canWrite)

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
    val material = models.pretestTarget
    if (pretest != null && material != null) {
        PretestScreen(pretest, material.title, tzOffset, canWrite, onBack = models::closePretest)
    } else {
        EstatisticasScreen(
            models.stats,
            models.topics,
            canWrite,
            onPretest = { models.openPretest(it.materialId, it.title) },
            onTrain = {
                models.gerar.train(it)
                onSection(Section.GERAR)
            },
            onSeeItems = {
                models.items.change(ItemFilter(topicId = it))
                onSection(Section.ITENS)
            },
        )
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
private fun BackToWorkspaces(model: AppModel, scope: CoroutineScope) {
    TextButton({ scope.launch { model.backToWorkspaces() } }, Modifier.testTag("back-to-workspaces")) {
        Text("‹ Workspaces")
    }
}

/** The notices that explain why the app cannot write, and how to fix it when the person can. */
@Composable
private fun Banners(model: AppModel) {
    UpdateBanner()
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
                Text("Liberar a gravação")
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

/** Asks before the app starts writing in the folder. */
@Composable
fun ClaimDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Gravar nesta pasta?") },
        text = {
            Text(
                "O MIND passará a gravar nesta pasta: suas revisões, itens e o tempo de estudo. " +
                    "Se o MIND antigo estiver aberto, feche-o antes.",
            )
        },
        confirmButton = {
            Button(onClick = onConfirm, modifier = Modifier.testTag("claim-confirm")) { Text("Gravar nesta pasta") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar") } },
    )
}
