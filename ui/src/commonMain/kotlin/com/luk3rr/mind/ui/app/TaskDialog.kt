/*
 * Filename: TaskDialog.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** Where a task is written: a new one or one that is there. */
@Composable
internal fun TaskDialog(model: PlanningModel, editor: TaskEditor) {
    if (editor.deleting) {
        DeleteTaskDialog(model, editor)
        return
    }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = model.boards::close,
        title = { Text(if (editor.taskUid == null) "Nova tarefa" else "Tarefa") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).testTag("task-dialog"),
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
        confirmButton = {
            Button(
                { scope.launch { model.boards.save() } },
                Modifier.testTag("task-save"),
                enabled = model.canWrite && editor.title.isNotBlank(),
            ) { Text("Salvar") }
        },
        dismissButton = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                if (editor.taskUid != null) {
                    TextButton(
                        { editor.deleting = true },
                        Modifier.testTag("task-delete"),
                        enabled = model.canWrite,
                    ) { Text("Apagar") }
                }
                if (editor.taskUid != null && editor.review.isNotBlank()) {
                    OutlinedButton(
                        { scope.launch { model.boards.markReviewed() } },
                        Modifier.testTag("task-reviewed"),
                        enabled = model.canWrite,
                    ) { Text("Marcar como revisada") }
                }
                TextButton(model.boards::close, Modifier.testTag("task-cancel")) { Text("Cancelar") }
            }
        },
    )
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
            Button(
                { scope.launch { model.boards.delete() } },
                Modifier.testTag("task-delete-confirm"),
                enabled = model.canWrite,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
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
