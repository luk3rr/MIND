/*
 * Filename: TaskDialog.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.DialogFooter
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val WIDE_DIALOG = 880.dp
private const val EXPANDED_SHARE = 0.96f

/** Where a task is written: a new one or one that is there. */
@Composable
internal fun TaskDialog(model: PlanningModel, editor: TaskEditor) {
    if (editor.deleting) {
        DeleteTaskDialog(model, editor)
        return
    }
    // The dialog of Material stops at a narrow width, too little to write in.
    val frame = if (editor.expanded) {
        Modifier.fillMaxWidth(EXPANDED_SHARE).fillMaxHeight(EXPANDED_SHARE)
    } else {
        Modifier.widthIn(max = WIDE_DIALOG).fillMaxWidth(EXPANDED_SHARE)
    }
    AlertDialog(
        onDismissRequest = model.boards::close,
        modifier = frame.testTag("task-window"),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            val id = model.plan?.subjects.orEmpty().flatMap { it.tasks }.firstOrNull { it.uid == editor.taskUid }?.id
            val name = if (editor.taskUid == null) "Nova tarefa" else "Tarefa"
            DialogTitle(editor) { Text(cardTitle(id, name, LocalPalette.current.muted)) }
        },
        text = {
            Column(
                Modifier.then(if (editor.expanded) Modifier.fillMaxHeight() else Modifier)
                    .verticalScroll(rememberScrollState()).testTag("task-dialog"),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                OutlinedTextField(
                    editor.title,
                    { editor.title = it },
                    Modifier.fillMaxWidth().testTag("task-title"),
                    label = { Text("Título") },
                    singleLine = true,
                )
                Place(model, editor)
                TaskFields(model, editor)
                Problem(model, "task-problem")
            }
        },
        confirmButton = { TaskFooter(model, editor) },
    )
}

/** Deleting the task stands alone on the left, away from closing and saving. */
@Composable
private fun TaskFooter(model: PlanningModel, editor: TaskEditor) {
    val scope = rememberCoroutineScope()
    DialogFooter(
        destructive = if (editor.taskUid == null) {
            null
        } else {
            {
                DangerButton(
                    { editor.deleting = true },
                    Modifier.testTag("task-delete"),
                    enabled = model.canWrite,
                ) { Text("Apagar") }
            }
        },
    ) {
        editor.taskUid?.let { uid ->
            TextButton({ model.boards.showHistory(uid) }, Modifier.testTag("task-history")) { Text("Histórico") }
        }
        TextButton(model.boards::close, Modifier.testTag("task-cancel")) { Text("Cancelar") }
        Button(
            { scope.launch { model.boards.save() } },
            Modifier.testTag("task-save"),
            enabled = model.canWrite && editor.title.isNotBlank(),
        ) { Text("Salvar") }
    }
}

/** What the dialog is, with the button that gives it the whole window or takes it back. */
@Composable
private fun DialogTitle(editor: TaskEditor, name: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        name()
        TextButton({ editor.expanded = !editor.expanded }, Modifier.testTag("task-expand")) {
            Text(if (editor.expanded) "Recolher" else "Expandir")
        }
    }
}

/** The subject and the lane of a task. */
@Composable
private fun Place(model: PlanningModel, editor: TaskEditor) {
    val subjects = model.plan?.subjects.orEmpty()
    val subject = model.plan?.subject(editor.subjectUid) ?: return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Chooser(
            "task-subject",
            "Assunto",
            subject.title,
            subjects.map { other ->
                Choice(other.title) {
                    other.lanes.firstOrNull()?.let {
                        if (other.uid != editor.subjectUid) editor.moveTo(other.uid, it.uid)
                    }
                }
            },
        )
        Chooser(
            "task-lane",
            "Raia",
            subject.lanes.firstOrNull { it.uid == editor.laneUid }?.title.orEmpty(),
            subject.lanes.map { lane -> Choice(lane.title) { editor.laneUid = lane.uid } },
        )
    }
}

@Composable
private fun DeleteTaskDialog(model: PlanningModel, editor: TaskEditor) {
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { editor.deleting = false },
        title = { Text("Apagar a tarefa?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text("A tarefa ${editor.title} será apagada.")
                Problem(model, "task-problem")
            }
        },
        confirmButton = {
            DangerButton(
                { scope.launch { model.boards.delete() } },
                Modifier.testTag("task-delete-confirm"),
                enabled = model.canWrite,
                confirm = true,
            ) { Text("Apagar tarefa") }
        },
        dismissButton = {
            TextButton({ editor.deleting = false }, Modifier.testTag("task-delete-cancel")) { Text("Cancelar") }
        },
    )
}

/** Why the last change was refused, inside a dialog. */
@Composable
internal fun Problem(model: PlanningModel, tag: String) {
    model.problem?.let {
        Text(it, Modifier.fillMaxWidth().testTag(tag), color = MaterialTheme.colorScheme.error)
    }
}
