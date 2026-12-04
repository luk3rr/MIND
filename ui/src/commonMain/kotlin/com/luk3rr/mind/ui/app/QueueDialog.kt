/*
 * Filename: QueueDialog.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private const val NO_WORKSPACE = "nenhum"

/** The names being edited, by subject: only what was typed and not saved yet. */
private class Names(private val model: PlanningModel) {
    val typed: SnapshotStateMap<String, String> = mutableStateMapOf()

    /** Saves the name typed for a subject; `false` when it was refused, and it stays in the field. */
    suspend fun save(subject: SubjectView): Boolean {
        val name = typed[subject.uid] ?: return true
        val saved = name == subject.title || model.rename(subject.uid, name)
        if (saved) typed.remove(subject.uid)
        return saved
    }

    suspend fun saveAll(): Boolean = model.plan?.queue.orEmpty().all { save(it) }
}

/** Where the queue is organized: the names, the order, the workspaces and what is added or deleted. */
@Composable
internal fun QueueDialog(model: PlanningModel) {
    val scope = rememberCoroutineScope()
    val names = remember(model) { Names(model) }
    var workspaces: List<WorkspaceInfo> by remember { mutableStateOf(emptyList()) }
    LaunchedEffect(model) { workspaces = model.workspaces() }
    // A name that is refused keeps the dialog open, so that it is not lost without a word.
    val close: () -> Unit = { scope.launch { if (names.saveAll()) model.closeOrganizer() } }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Organizar fila") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).testTag("queue-dialog"),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                val queue = model.plan?.queue.orEmpty()
                queue.forEachIndexed { index, subject ->
                    QueueLine(model, names, subject, workspaces, index > 0, index < queue.lastIndex)
                    HorizontalDivider()
                }
                NewSubject(model)
                model.problem?.let {
                    Text(
                        it,
                        Modifier.fillMaxWidth().testTag("queue-problem"),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = { Button(close, Modifier.testTag("queue-close")) { Text("Fechar") } },
    )
}

@Composable
private fun QueueLine(
    model: PlanningModel,
    names: Names,
    subject: SubjectView,
    workspaces: List<WorkspaceInfo>,
    canGoUp: Boolean,
    canGoDown: Boolean,
) {
    val scope = rememberCoroutineScope()
    var focused by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        OutlinedTextField(
            names.typed[subject.uid] ?: subject.title,
            { names.typed[subject.uid] = it },
            Modifier.fillMaxWidth().testTag("queue-name-${subject.uid}").onFocusChanged {
                if (focused && !it.isFocused) scope.launch { names.save(subject) }
                focused = it.isFocused
            },
            enabled = model.plan?.writable == true,
            singleLine = true,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            WorkspaceChooser(model, subject, workspaces)
            OutlinedButton(
                { scope.launch { model.move(subject.uid, up = true) } },
                Modifier.testTag("queue-up-${subject.uid}"),
                enabled = model.canWrite && canGoUp,
            ) { Text("↑") }
            OutlinedButton(
                { scope.launch { model.move(subject.uid, up = false) } },
                Modifier.testTag("queue-down-${subject.uid}"),
                enabled = model.canWrite && canGoDown,
            ) { Text("↓") }
            TextButton(
                { model.askToDelete(subject) },
                Modifier.testTag("queue-delete-${subject.uid}"),
                enabled = model.canWrite,
            ) { Text("Apagar") }
        }
    }
}

@Composable
private fun WorkspaceChooser(model: PlanningModel, subject: SubjectView, workspaces: List<WorkspaceInfo>) {
    val scope = rememberCoroutineScope()
    val choices = listOf(Choice(NO_WORKSPACE) { scope.launch { model.link(subject.uid, null) } }) +
        workspaces.map { workspace ->
            Choice(workspace.name) { scope.launch { model.link(subject.uid, workspace.id) } }
        }
    Chooser(
        "queue-workspace-${subject.uid}",
        "Workspace",
        subject.workspace?.name ?: NO_WORKSPACE,
        choices,
        model.canWrite,
    )
}

@Composable
private fun NewSubject(model: PlanningModel) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        OutlinedTextField(
            title,
            { title = it },
            Modifier.weight(1f).testTag("subject-title"),
            label = { Text("Novo assunto") },
            placeholder = { Text("Matéria, idioma, projeto…") },
            singleLine = true,
        )
        OutlinedButton(
            { scope.launch { if (model.create(title)) title = "" } },
            Modifier.testTag("subject-add"),
            enabled = model.canWrite && title.isNotBlank(),
        ) { Text("Adicionar") }
    }
}

/** What goes away with a subject, in words. */
internal fun deletionText(tasks: Int): String {
    val what = when (tasks) {
        0 -> "As raias dele serão apagadas."
        1 -> "A tarefa e as raias dele serão apagadas."
        else -> "As $tasks tarefas e as raias dele serão apagadas."
    }
    return "$what Para só tirá-lo da fila, use Concluir assunto."
}

@Composable
internal fun DeleteSubjectDialog(model: PlanningModel, subject: SubjectView) {
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = model::keep,
        title = { Text("Apagar o assunto ${subject.title}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(deletionText(subject.taskCount), Modifier.testTag("delete-text"))
                model.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                { scope.launch { model.delete() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("delete-confirm"),
                enabled = model.canWrite,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Apagar assunto e tarefas") }
        },
        dismissButton = { TextButton(model::keep, Modifier.testTag("delete-cancel")) { Text("Cancelar") } },
    )
}
