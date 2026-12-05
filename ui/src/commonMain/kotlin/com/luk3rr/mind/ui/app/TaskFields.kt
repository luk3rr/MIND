/*
 * Filename: TaskFields.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import com.luk3rr.mind.core.planning.mayBeParent
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space

private const val NOTE_LINES = 3
private const val NO_PARENT = "Nenhuma"

/** Everything of a task besides its title and place, all of it optional. */
@Composable
internal fun TaskFields(model: PlanningModel, editor: TaskEditor) {
    Markers(model, editor)
    OutlinedTextField(
        editor.stoppedAt,
        { editor.stoppedAt = it },
        Modifier.fillMaxWidth().testTag("task-stopped"),
        label = { Text("Onde parei") },
        minLines = NOTE_LINES,
    )
    OutlinedTextField(
        editor.review,
        { editor.review = it },
        Modifier.fillMaxWidth().testTag("task-review"),
        label = { Text("O que revisar") },
        placeholder = { Text("Enquanto houver texto aqui, a revisão fica pendente") },
        minLines = NOTE_LINES,
    )
    Tags(editor)
    OutlinedTextField(
        editor.due,
        { editor.due = it },
        Modifier.testTag("task-due"),
        label = { Text("Prazo (opcional)") },
        placeholder = { Text("dd/mm/aaaa") },
        singleLine = true,
    )
    Parent(model, editor)
}

@Composable
private fun Markers(model: PlanningModel, editor: TaskEditor) {
    Column {
        Text("O que foi feito", style = MaterialTheme.typography.bodySmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            model.plan?.markers.orEmpty().forEach { marker ->
                LabeledCheck(marker.title, marker.uid in editor.markers, "task-marker-${marker.uid}") {
                    editor.check(marker.uid, it)
                }
            }
            TextButton(
                model.boards::organizeMarkers,
                Modifier.testTag("task-edit-markers"),
                enabled = model.canWrite,
            ) { Text("Editar marcadores") }
        }
    }
}

@Composable
private fun Tags(editor: TaskEditor) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            OutlinedTextField(
                editor.newTag,
                { editor.newTag = it },
                Modifier.weight(1f).testTag("task-new-tag"),
                label = { Text("Tags") },
                placeholder = { Text("Nova tag") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { editor.addTag() }),
                singleLine = true,
            )
            OutlinedButton(editor::addTag, Modifier.testTag("task-add-tag"), enabled = editor.newTag.isNotBlank()) {
                Text("Adicionar")
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            editor.tags.forEachIndexed { index, tag ->
                OutlinedButton({ editor.removeTag(tag) }, Modifier.testTag("task-tag-$index")) { Text("#$tag ×") }
            }
        }
    }
}

/** The parent of a task: one level only, so a task with children has none. */
@Composable
private fun Parent(model: PlanningModel, editor: TaskEditor) {
    val subject = model.plan?.subject(editor.subjectUid) ?: return
    val hasChildren = subject.tasks.any { it.uid == editor.taskUid && it.children > 0 }
    val candidates = subject.tasks.filter { subject.mayBeParent(it, editor.taskUid) }
    Column {
        Chooser(
            "task-parent",
            "Tarefa pai",
            subject.tasks.firstOrNull { it.uid == editor.parentUid }?.title ?: NO_PARENT,
            listOf(Choice(NO_PARENT) { editor.parentUid = null }) +
                candidates.map { candidate -> Choice(candidate.title) { editor.parentUid = candidate.uid } },
            enabled = !hasChildren,
        )
        Text(
            if (hasChildren) "Esta tarefa tem filhas, e há um só nível." else "Um só nível: filhas não aparecem aqui.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
