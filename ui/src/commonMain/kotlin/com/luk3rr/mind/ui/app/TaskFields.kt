/*
 * Filename: TaskFields.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.planning.filterOptions
import com.luk3rr.mind.core.planning.mayBeParent
import com.luk3rr.mind.ui.controls.DateField
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TagPicker
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space

private const val DESCRIPTION_LINES = 5
private const val NO_PARENT = "Nenhuma"

/** Everything of a task besides its title and place, all of it optional. */
@Composable
internal fun TaskFields(model: PlanningModel, editor: TaskEditor) {
    Markers(model, editor)
    OutlinedTextField(
        editor.description,
        { editor.description = it },
        Modifier.fillMaxWidth().testTag("task-description"),
        label = { Text("Descrição") },
        minLines = DESCRIPTION_LINES,
    )
    Tags(model, editor)
    DateField("task-due", "Prazo (opcional)", editor.due, model.plan?.today.orEmpty()) { editor.due = it }
    Parent(model, editor)
}

@Composable
private fun Markers(model: PlanningModel, editor: TaskEditor) {
    Column {
        Text("Categorias", style = MaterialTheme.typography.bodySmall)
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
            ) { Text("Editar categorias") }
        }
    }
}

@Composable
private fun Tags(model: PlanningModel, editor: TaskEditor) {
    TagPicker(
        editor.tags,
        model.plan?.filterOptions()?.tags.orEmpty(),
        editor.newTag,
        { editor.newTag = it },
        editor::addTag,
        editor::removeTag,
        testTag = "task",
    )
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
            subject.tasks.firstOrNull { it.uid == editor.parentUid }?.let { cardName(it.id, it.title) } ?: NO_PARENT,
            listOf(Choice(NO_PARENT) { editor.parentUid = null }) +
                candidates.map { candidate ->
                    Choice(cardName(candidate.id, candidate.title)) { editor.parentUid = candidate.uid }
                },
            enabled = !hasChildren,
        )
        Text(
            if (hasChildren) "Esta tarefa tem filhas, e há um só nível." else "Um só nível: filhas não aparecem aqui.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
