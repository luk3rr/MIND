/*
 * Filename: WorkspacesScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

private const val MAX_NAME = 80

/** What the person is doing to the list of workspaces. */
private sealed interface WorkspaceAction {
    data object Create : WorkspaceAction

    data class Rename(val workspace: WorkspaceInfo) : WorkspaceAction

    data class Delete(val workspace: WorkspaceInfo) : WorkspaceAction
}

/** The workspaces of the data folder: open one, make a new one, rename or delete (typing its name to confirm). */
@Composable
fun WorkspacesScreen(model: AppModel, stage: Stage.Workspaces, onPick: (WorkspaceInfo) -> Unit) {
    var action: WorkspaceAction? by remember { mutableStateOf(null) }
    var backupProblem: String? by remember { mutableStateOf(null) }
    val scope = rememberCoroutineScope()
    val saver = LocalBackupSaver.current
    Column(
        Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Workspaces",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        model.backupNotice?.let { Notice(it, MaterialTheme.colorScheme.primary, Modifier.testTag("backup-notice")) }
        backupProblem?.let { Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("backup-error")) }
        if (stage.list.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    "Crie seu primeiro workspace para organizar um assunto de estudo.",
                    Modifier.padding(24.dp).testTag("workspaces-empty"),
                )
            }
        }
        stage.list.forEach { workspace ->
            Row(
                workspace,
                onPick,
                { action = it },
                saver?.let { save ->
                    {
                        scope.launch {
                            backupProblem =
                                model.exportBackup(workspace.id, save)
                        }
                    }
                },
            )
        }
        ListActions(model, onNew = { action = WorkspaceAction.Create }, onProblem = { backupProblem = it })
    }
    action?.let { WorkspaceDialog(it, model) { action = null } }
}

/** The buttons under the list: a new workspace, a backup to import, another folder and the devices. */
@Composable
private fun ListActions(model: AppModel, onNew: () -> Unit, onProblem: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    val chooser = LocalBackupChooser.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onNew, Modifier.heightIn(min = TOUCH_TARGET).testTag("workspace-new")) { Text("Novo workspace") }
        if (chooser != null) {
            OutlinedButton(
                { scope.launch { onProblem(model.importBackup(chooser)) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("backup-import"),
            ) { Text("Importar backup") }
        }
        OutlinedButton({ model.leave() }, Modifier.heightIn(min = TOUCH_TARGET)) { Text("Trocar de pasta") }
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
    onPick: (WorkspaceInfo) -> Unit,
    onAction: (WorkspaceAction) -> Unit,
    onExport: (() -> Unit)?,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(workspace.name, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    { onPick(workspace) },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("open-${workspace.id}"),
                ) { Text("Abrir") }
                if (onExport != null) {
                    OutlinedButton(
                        onExport,
                        Modifier.heightIn(min = TOUCH_TARGET).testTag("export-${workspace.id}"),
                    ) { Text("Exportar") }
                }
                OutlinedButton(
                    { onAction(WorkspaceAction.Rename(workspace)) },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("rename-${workspace.id}"),
                ) { Text("Renomear") }
                OutlinedButton(
                    { onAction(WorkspaceAction.Delete(workspace)) },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("delete-${workspace.id}"),
                ) { Text("Excluir") }
            }
        }
    }
}

private fun title(action: WorkspaceAction) = when (action) {
    WorkspaceAction.Create -> "Novo workspace"
    is WorkspaceAction.Rename -> "Renomear workspace"
    is WorkspaceAction.Delete -> "Excluir workspace"
}

private fun confirmLabel(action: WorkspaceAction) = when (action) {
    WorkspaceAction.Create -> "Criar"
    is WorkspaceAction.Rename -> "Salvar"
    is WorkspaceAction.Delete -> "Excluir"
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
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title(action)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (deleting != null) {
                    Text(
                        "Excluir o workspace \"${deleting.workspace.name}\" apaga todos os seus materiais, cards e " +
                            "histórico. Isso não pode ser desfeito. Digite o nome para confirmar.",
                    )
                }
                OutlinedTextField(
                    text,
                    { text = it.take(MAX_NAME * 2) },
                    label = { Text("Nome do workspace") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("workspace-name"),
                )
                problem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("workspace-error"))
                }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = apply(action, model, text)
                        if (problem == null) onClose()
                    }
                },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("workspace-confirm"),
                enabled = deleting == null || text.trim() == deleting.workspace.name,
                colors =
                if (deleting != null) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) { Text(confirmLabel(action)) }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}
