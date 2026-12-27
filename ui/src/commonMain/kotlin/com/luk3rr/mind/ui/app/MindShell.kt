/*
 * Filename: MindShell.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.StudyFilter
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.listing.ItemFilter
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.TextButton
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
        ShellModels(
            core,
            workspace.id,
            nowMs,
            sync,
            model.planning,
            model.readingMode,
            { screen -> model.filterStore(workspace.id, screen) },
        ) { target -> model.openMaterial(workspace, target) }.also { models ->
            model.materialPlaced = { workspaceId, materialId, page ->
                if (workspaceId == models.workspaceId) models.biblioteca.placed(materialId, page)
            }
        }
    }
    val sections = Section.entries.filter {
        (it != Section.DISPOSITIVOS || sync != null) && (it != Section.ACERVO || model.acervo.available)
    }
    // A section remembered from a run that could synchronize may not exist in this one.
    val section = model.section.takeIf { it in sections } ?: Section.HOJE
    val scope = rememberCoroutineScope()
    ShowAskedPassage(model, models)
    KeepTimer(core, workspace.id, enabled = !model.readOnly) { models.windows.anyFocused }
    val pictures = remember(core, workspace.id) { PictureLoader(core, workspace.id) }
    LaunchedEffect(core, workspace.id, model.readOnly) {
        if (!model.readOnly) removeUnusedPictures(core, workspace.id)
    }
    val choose = { next: Section ->
        models.closeSubScreens()
        model.goTo(next)
    }
    ShellBack(model, models)
    val screen = ShellScreen(model, workspace, models, sections, section, choose, keyboardHints)
    val content: @Composable (Modifier, Boolean) -> Unit = { modifier, wide ->
        ShellContent(screen, pictures, modifier, wide) {
            if (section == Section.ACERVO) {
                AcervoScreen(
                    model.acervo,
                    onDevices = { model.goTo(Section.DISPOSITIVOS) }.takeIf { model.sync != null },
                )
            } else {
                SectionContent(section, model::goTo, models, !model.readOnly, tzOffset, keyboardHints, scanQr, scope) {
                    scope.launch { model.openLinked(it, workspace.id) }
                }
            }
        }
    }
    CompositionLocalProvider(LocalDataRevision provides model.revision) {
        val chrome = chromeOf(model, workspace, core, models, syncBarOf(models.sync, tzOffset, choose))
        ShellFrame(section, choose, chrome, menuOf(sections), model.readsBare, content)
    }
    QuickSwitcher(inMenuOrder(sections), choose)
    DetachedReaders(models.windows, pictures, !model.readOnly, keyboardHints)
    if (model.askingToClaim) {
        ClaimDialog(model.claimToUpdate != null, { scope.launch { model.claim() } }, model::cancelClaim)
    }
}

/** Shows the passage a mention asked for, once the screens of its workspace are there. */
@Composable
private fun ShowAskedPassage(model: AppModel, models: ShellModels) {
    LaunchedEffect(models, model.pendingChunks) {
        val asked = model.pendingChunks ?: return@LaunchedEffect
        models.biblioteca.openSource(asked)
        model.pendingChunks = null
    }
}

/** Back closes what is open over the screen, then walks the sections again, then leaves for the workspaces. */
@Composable
private fun ShellBack(model: AppModel, models: ShellModels) {
    val scope = rememberCoroutineScope()
    SystemBack(enabled = true) {
        val close = models.closerOfSubScreen()
        when {
            model.pdfs.visible != null -> model.hidePdf()

            close != null -> close()

            model.hasPreviousSection -> {
                models.closeSubScreens()
                model.previousSection()
            }

            else -> scope.launch { model.backToWorkspaces() }
        }
    }
}

/** The screen of a section, with the sub-screen the section has open (pending feedback, pre-test). */
@Suppress("CyclomaticComplexMethod") // one branch for each section of the menu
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
    openWorkspace: (Int) -> Unit,
) {
    when (section) {
        Section.HOJE -> TodaySection(onSection, models, canWrite, tzOffset)

        Section.PLANO -> PlanSection(models.planning, openWorkspace)

        Section.TAREFAS -> TarefasScreen(models.planning)

        Section.ESTUDAR -> {
            val newItem = newItemButton(models.novoItem, canWrite, question = false)
            NewItemNotice(models.novoItem)
            EstudarScreen(
                models.study,
                tzOffset,
                keyboardHints,
                canWrite,
                newItem,
                models.novoItem.created,
                onBack = { onSection(Section.HOJE) },
            )
        }

        Section.PRATICAR -> PraticarSection(models, canWrite, keyboardHints)

        Section.CADERNO -> {
            val newItem = newItemButton(models.novoItem, canWrite, question = false)
            NewItemNotice(models.novoItem)
            CadernoScreen(
                models.caderno,
                onRedo = {
                    models.praticar.enableRedo()
                    onSection(Section.PRATICAR)
                },
                onStudy = { onSection(Section.ESTUDAR) },
                newItem = newItem,
            )
        }

        Section.BIBLIOTECA ->
            BibliotecaScreen(
                models.biblioteca,
                canWrite,
                LibraryPretests(models::hasUnfinishedPretest) { id, title ->
                    models.openPretest(id, title)
                    onSection(Section.ESTATISTICAS)
                },
            )

        Section.ACERVO -> Unit

        // shown by the shell itself, which owns the model

        Section.GERAR -> GerarSection(models, canWrite, onSection)

        Section.CHAT -> ChatScreen(models.chat, canWrite, longScope)

        Section.REVISAO, Section.ITENS -> ItemsSections(section, models, canWrite)

        Section.CONFIGURACOES, Section.DISPOSITIVOS -> SettingsSections(section, models, canWrite, tzOffset, scanQr)

        Section.TEMPO -> TempoScreen(models.time, models.nowMs, canWrite)

        Section.ESTATISTICAS -> EstatisticasSection(models, onSection, canWrite, tzOffset, longScope)
    }
}

/** The settings, or the synchronization with other devices where the app has it. */
@Composable
private fun SettingsSections(
    section: Section,
    models: ShellModels,
    canWrite: Boolean,
    tzOffset: (Long) -> Int,
    scanQr: (suspend () -> String?)?,
) {
    if (section == Section.CONFIGURACOES) {
        ConfiguracoesScreen(models.configuracoes, canWrite, tzOffset)
    } else {
        models.sync?.let { SyncContent(it, tzOffset, scanQr, models.workspaceId) }
    }
}

/** The statistics, or the pre-test of a material when that screen is open over them. */
@Composable
private fun EstatisticasSection(
    models: ShellModels,
    onSection: (Section) -> Unit,
    canWrite: Boolean,
    tzOffset: (Long) -> Int,
    longScope: CoroutineScope,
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
            MaterialActions(
                study = {
                    // The queue is asked again even if the study screen already holds a card of another filter.
                    longScope.launch { models.study.change { choose(StudyFilter(materialId = it.materialId)) } }
                    onSection(Section.ESTUDAR)
                },
                pretest = { models.openPretest(it.materialId, it.title) },
            ),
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
        ?: run {
            val newItem = newItemButton(models.novoItem, canWrite, question = true)
            NewItemNotice(models.novoItem)
            PraticarScreen(
                models.praticar,
                keyboardHints,
                canWrite,
                newItem,
                models.novoItem.created,
                onPending = models::openPending,
            )
        }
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

/** The screen of synchronization that is open. */
@Composable
internal fun SyncContent(
    sync: SyncModel,
    tzOffset: (Long) -> Int,
    scanQr: (suspend () -> String?)?,
    workspaceId: Int? = null,
    hasWorkspaces: Boolean = true,
) {
    when (sync.view) {
        SyncView.Devices -> DispositivosScreen(sync, tzOffset, workspaceId)
        SyncView.Pair -> PairScreen(sync, scanQr, hasWorkspaces)
        SyncView.Connect -> ConnectScreen(sync, scanQr, hasWorkspaces)
        SyncView.History -> HistoryScreen(sync, tzOffset)
        SyncView.Lost -> LostScreen(sync, tzOffset)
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
fun ClaimDialog(updating: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Gravar nesta pasta?") },
        text = {
            val update =
                "Os dados desta pasta são de uma versão anterior e precisam ser atualizados para abrir. " +
                    "Antes de converter um workspace, o MIND guarda uma cópia do banco em format-backups, " +
                    "dentro da pasta dele. "
            Text(
                (if (updating) update else "") +
                    "O MIND passará a gravar nesta pasta: suas revisões, itens e o tempo de estudo. " +
                    "Se o MIND antigo estiver aberto, feche-o antes.",
                Modifier.testTag("claim-text"),
            )
        },
        confirmButton = {
            Button(onClick = onConfirm, modifier = Modifier.testTag("claim-confirm")) { Text("Gravar nesta pasta") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar") } },
    )
}
