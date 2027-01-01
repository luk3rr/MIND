/*
 * Filename: WorkspacesScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions") // one small composable per part of the screen

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.listing.sliceOf
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.ContextMenuArea
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.FoldButton
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.PanelResize
import com.luk3rr.mind.ui.controls.SidePanelLayout
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.hasRoomForSidePanel
import kotlinx.coroutines.launch

private const val MAX_NAME = 80

/** What the person is doing to the list of workspaces. */
private sealed interface WorkspaceAction {
    data object Create : WorkspaceAction

    data class Rename(val workspace: WorkspaceInfo) : WorkspaceAction

    data class Delete(val workspace: WorkspaceInfo) : WorkspaceAction
}

/**
 * The workspaces of the data folder: open one, make a new one, rename, archive or delete (typing its name to
 * confirm). The collections sit beside them, or over them as a drawer when the width is short.
 */
@Composable
fun WorkspacesScreen(model: AppModel, stage: Stage.Workspaces, onPick: (WorkspaceInfo) -> Unit) {
    var collectionAction: CollectionAction? by remember { mutableStateOf(null) }
    var drawer by remember { mutableStateOf(false) }
    val collections = model.collections
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val overlay = !hasRoomForSidePanel(maxWidth)
        SidePanelLayout(
            open = !overlay || drawer,
            overlay = overlay,
            dismiss = { drawer = false },
            panel = {
                CollectionPanel(
                    collections,
                    stage.list.size,
                    collections.view.unassigned(stage.list.map { it.id }).size,
                    { collectionAction = it },
                ) { if (overlay) drawer = false }
            },
            modifier = Modifier.fillMaxSize(),
            resize = PanelResize(model.collectionsWidth, "collections-panel"),
        ) {
            WorkspaceList(model, stage, onPick, { collectionAction = it }, if (overlay) ({ drawer = true }) else null)
        }
    }
    collectionAction?.let { CollectionDialog(it, collections) { collectionAction = null } }
}

@Composable
private fun WorkspaceList(
    model: AppModel,
    stage: Stage.Workspaces,
    onPick: (WorkspaceInfo) -> Unit,
    ask: (CollectionAction) -> Unit,
    openPanel: (() -> Unit)?,
) {
    var action: WorkspaceAction? by remember { mutableStateOf(null) }
    var backupProblem: String? by remember { mutableStateOf(null) }
    var backing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val saver = LocalBackupSaver.current
    val collections = model.collections
    var query by remember { mutableStateOf("") }
    val shown = findByName(collections.narrow(stage.list), query)
    Column(
        Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Workspaces",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        if (openPanel != null) {
            OutlinedButton(openPanel, Modifier.heightIn(min = TOUCH_TARGET).testTag("collections-open")) {
                Text("Coleções")
            }
        }
        Notices(model, backupProblem)
        (collections.choice as? CollectionChoice.One)?.let { chosen -> AbsentNote(collections, chosen.uid) }
        if (stage.list.isNotEmpty()) {
            OutlinedTextField(
                query,
                { query = it },
                Modifier.fillMaxWidth().testTag("workspace-search"),
                placeholder = { Text("Buscar workspace") },
                singleLine = true,
            )
        }
        EmptyNote(model, stage.list.isEmpty(), shown.isEmpty()) { action = WorkspaceAction.Create }
        shown.forEach { workspace ->
            Row(
                workspace,
                collections.view.of(workspace.id).map { it.name },
                collections.view.writable,
                onPick,
                { action = it },
                { ask(CollectionAction.Assign(workspace)) },
                { scope.launch { backupProblem = model.archiveWorkspace(workspace.id) } },
                saver?.let { save -> { scope.launch { backupProblem = model.exportBackup(workspace.id, save) } } },
            )
        }
        ArchivedWorkspaces(model, stage.archived, { backupProblem = it }) { action = WorkspaceAction.Delete(it) }
        ListActions(model, { action = WorkspaceAction.Create }.takeIf { stage.list.isNotEmpty() }, { backing = true }) {
            backupProblem =
                it
        }
    }
    action?.let { WorkspaceDialog(it, model) { action = null } }
    if (backing) CollectionsBackupDialog(collections.backup, collections.view.writable) { backing = false }
}

/** The archived workspaces, folded away: each can be brought back, or deleted for good. */
@Composable
private fun ArchivedWorkspaces(
    model: AppModel,
    archived: List<WorkspaceInfo>,
    onProblem: (String?) -> Unit,
    onDelete: (WorkspaceInfo) -> Unit,
) {
    val scope = rememberCoroutineScope()
    if (archived.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        FoldButton(open, "Arquivados", { open = !open }, Modifier.testTag("archived-fold"))
        Text("Arquivados (${archived.size})", style = MaterialTheme.typography.titleMedium)
    }
    if (!open) return
    archived.forEach { workspace ->
        Card(Modifier.fillMaxWidth().testTag("archived-${workspace.id}")) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(workspace.name, style = MaterialTheme.typography.titleMedium)
                ButtonRow {
                    OutlinedButton(
                        { scope.launch { onProblem(model.restoreWorkspace(workspace.id)) } },
                        Modifier.heightIn(min = TOUCH_TARGET).testTag("restore-${workspace.id}"),
                    ) { Text("Restaurar") }
                    ActionMenu(
                        listOf(
                            MenuAction("Apagar", "delete-${workspace.id}", destructive = true) { onDelete(workspace) },
                        ),
                        "workspace-more-${workspace.id}",
                    )
                }
            }
        }
    }
}

/** The workspaces whose name has every word of [query], ignoring case and accents; all of them when it is blank. */
internal fun findByName(all: List<WorkspaceInfo>, query: String): List<WorkspaceInfo> =
    sliceOf(all, query, 1, all.size.coerceAtLeast(1)) { it.name }.matched

/** What the last actions of the list have to say: the error, the device just paired and the backup. */
@Composable
private fun Notices(model: AppModel, backupProblem: String?) {
    model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    model.connecting.notice?.let {
        val color = if (it.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        Notice(it.text, color, Modifier.testTag("connect-notice"))
    }
    model.backupNotice?.let { Notice(it, MaterialTheme.colorScheme.primary, Modifier.testTag("backup-notice")) }
    backupProblem?.let { Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("backup-error")) }
}

/** What to say when there is no workspace to show: none at all, or none in the collection chosen. */
@Composable
private fun EmptyNote(model: AppModel, noneAtAll: Boolean, noneHere: Boolean, onNew: () -> Unit) {
    if (noneAtAll) {
        FirstWorkspace(model, onNew)
    } else if (noneHere) {
        Card(Modifier.fillMaxWidth()) {
            Text("Nenhum workspace aqui.", Modifier.padding(24.dp).testTag("workspaces-none-here"))
        }
    }
}

/** The list of a folder without workspaces: make the first one, or bring the ones of another device. */
@Composable
private fun FirstWorkspace(model: AppModel, onNew: () -> Unit) {
    val scope = rememberCoroutineScope()
    val syncs = model.sync != null
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (syncs) {
                    "Crie seu primeiro workspace ou traga os de outro aparelho."
                } else {
                    "Crie seu primeiro workspace para organizar um assunto de estudo."
                },
                Modifier.testTag("workspaces-empty"),
            )
            ButtonRow {
                Button(onNew, Modifier.heightIn(min = TOUCH_TARGET).testTag("workspace-new")) {
                    Text("Novo workspace")
                }
                if (syncs) {
                    OutlinedButton(
                        { scope.launch { model.connectDevice() } },
                        Modifier.heightIn(min = TOUCH_TARGET).testTag("empty-sync"),
                    ) { Text("Sincronizar com outro aparelho") }
                }
            }
        }
    }
}

/** Buttons side by side that go to the next line whole, so no word of theirs is ever cut. */
@Composable
private fun ButtonRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/** Says how many workspaces of the chosen collection are not on this device. */
@Composable
private fun AbsentNote(collections: CollectionsModel, uid: String) {
    val absent = collections.view.collection(uid)?.absent ?: 0
    if (absent > 0) {
        val text = if (absent == 1) {
            "1 workspace desta coleção não está neste aparelho."
        } else {
            "$absent workspaces desta coleção não estão neste aparelho."
        }
        Text(text, Modifier.testTag("collection-absent"), style = MaterialTheme.typography.bodySmall)
    }
}

/** The buttons under the list: a new workspace, a backup to import, another folder and the devices. */
@Composable
private fun ListActions(model: AppModel, onNew: (() -> Unit)?, onBackup: () -> Unit, onProblem: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    val chooser = LocalBackupChooser.current
    // They go to the next line when the window is too narrow, instead of squeezing each other.
    ButtonRow {
        onNew?.let {
            Button(it, Modifier.heightIn(min = TOUCH_TARGET).testTag("workspace-new")) { Text("Novo workspace") }
        }
        if (chooser != null) {
            OutlinedButton(
                { scope.launch { onProblem(model.importBackup(chooser)) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("backup-import"),
            ) { Text("Importar backup") }
        }
        if (LocalBackupSaver.current != null || chooser != null) {
            OutlinedButton(onBackup, Modifier.heightIn(min = TOUCH_TARGET).testTag("collections-backup")) {
                Text("Backup das coleções…")
            }
        }
        OutlinedButton({ model.leave() }, Modifier.heightIn(min = TOUCH_TARGET)) { Text("Trocar de pasta") }
        if (model.acervo.available) {
            OutlinedButton(
                { model.openAcervo() },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("open-acervo"),
            ) { Text("Acervo") }
        }
        if (model.sync != null) {
            OutlinedButton(
                { model.openDevices() },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("open-devices"),
            ) { Text("Dispositivos") }
        }
    }
}

@Composable
private fun Row(
    workspace: WorkspaceInfo,
    collections: List<String>,
    canGroup: Boolean,
    onPick: (WorkspaceInfo) -> Unit,
    onAction: (WorkspaceAction) -> Unit,
    onGroup: () -> Unit,
    onArchive: () -> Unit,
    onExport: (() -> Unit)?,
) {
    val menu = listOfNotNull(
        MenuAction("Abrir", "context-open-${workspace.id}") { onPick(workspace) },
        onExport?.let { MenuAction("Exportar", "context-export-${workspace.id}", run = it) },
        MenuAction("Coleções…", "context-collections-${workspace.id}", run = onGroup).takeIf { canGroup },
        MenuAction("Renomear", "context-rename-${workspace.id}") { onAction(WorkspaceAction.Rename(workspace)) },
        MenuAction("Arquivar", "context-archive-${workspace.id}", run = onArchive),
        MenuAction("Apagar", "context-delete-${workspace.id}", destructive = true) {
            onAction(WorkspaceAction.Delete(workspace))
        },
    )
    ContextMenuArea(actions = menu) {
        WorkspaceCard(workspace, collections, canGroup, onPick, onAction, onGroup, onArchive, onExport)
    }
}

@Composable
private fun WorkspaceCard(
    workspace: WorkspaceInfo,
    collections: List<String>,
    canGroup: Boolean,
    onPick: (WorkspaceInfo) -> Unit,
    onAction: (WorkspaceAction) -> Unit,
    onGroup: () -> Unit,
    onArchive: () -> Unit,
    onExport: (() -> Unit)?,
) {
    val more = listOfNotNull(
        onExport?.let { MenuAction("Exportar", "export-${workspace.id}", run = it) },
        MenuAction("Coleções…", "collections-${workspace.id}", run = onGroup).takeIf { canGroup },
        MenuAction("Renomear", "rename-${workspace.id}") { onAction(WorkspaceAction.Rename(workspace)) },
        MenuAction("Arquivar", "archive-${workspace.id}", run = onArchive),
        MenuAction("Apagar", "delete-${workspace.id}", destructive = true) {
            onAction(WorkspaceAction.Delete(workspace))
        },
    )
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(workspace.name, style = MaterialTheme.typography.titleMedium)
            if (collections.isNotEmpty()) {
                Text(
                    collections.joinToString(" · "),
                    Modifier.testTag("collections-of-${workspace.id}"),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    { onPick(workspace) },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("open-${workspace.id}"),
                ) { Text("Abrir") }
                ActionMenu(more, "workspace-more-${workspace.id}")
            }
        }
    }
}

private fun title(action: WorkspaceAction) = when (action) {
    WorkspaceAction.Create -> "Novo workspace"
    is WorkspaceAction.Rename -> "Renomear workspace"
    is WorkspaceAction.Delete -> "Apagar workspace"
}

private fun confirmLabel(action: WorkspaceAction) = when (action) {
    WorkspaceAction.Create -> "Criar"
    is WorkspaceAction.Rename -> "Salvar"
    is WorkspaceAction.Delete -> "Apagar"
}

/** Makes the change the dialog asked for; the message says why it was refused, `null` when it was made. */
private suspend fun apply(action: WorkspaceAction, model: AppModel, text: String): String? = when (action) {
    WorkspaceAction.Create -> model.createWorkspace(text)
    is WorkspaceAction.Rename -> model.renameWorkspace(action.workspace.id, text)
    is WorkspaceAction.Delete -> model.deleteWorkspace(action.workspace.id)
}

@Composable
private fun WorkspaceDialog(action: WorkspaceAction, model: AppModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember(action) { mutableStateOf((action as? WorkspaceAction.Rename)?.workspace?.name.orEmpty()) }
    var problem: String? by remember(action) { mutableStateOf(null) }
    val deleting = action as? WorkspaceAction.Delete
    val confirm: () -> Unit = {
        scope.launch {
            problem = apply(action, model, text)
            if (problem == null) onClose()
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title(action)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (deleting != null) {
                    Text(
                        "Apagar o workspace \"${deleting.workspace.name}\" destrói todos os seus materiais, cards e " +
                            "histórico. Isso não pode ser desfeito. Digite o nome para confirmar.",
                    )
                }
                OutlinedTextField(
                    text,
                    { text = it.take(MAX_NAME * 2) },
                    label = { Text("Nome do workspace") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("workspace-name"),
                    onConfirm = confirm.takeIf { deleting == null },
                )
                problem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("workspace-error"))
                }
            }
        },
        confirmButton = {
            DangerButton(
                confirm,
                Modifier.heightIn(min = TOUCH_TARGET).testTag("workspace-confirm"),
                enabled = deleting == null || text.trim() == deleting.workspace.name,
                confirm = true,
                danger = deleting != null,
            ) { Text(confirmLabel(action)) }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}
