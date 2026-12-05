/*
 * Filename: TaskSummary.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.luk3rr.mind.core.planning.DueDates
import com.luk3rr.mind.core.planning.DueView
import com.luk3rr.mind.core.planning.MarkerView
import com.luk3rr.mind.core.planning.TaskView
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private const val SUMMARY_LINES = 3

/** What a due date says; the words tell it apart too, not only the color. */
internal fun dueText(due: DueView): String =
    if (due.overdue) "venceu em ${DueDates.written(due.date)}" else "prazo ${DueDates.written(due.date)}"

/** What is written on a task, in short, under its title. */
@Composable
internal fun TaskSummary(task: TaskView, markers: List<MarkerView>, done: Boolean) {
    val palette = LocalPalette.current
    task.parent?.let { Small("↳ em ${it.title}", palette.muted) }
    Wrapped {
        markers.forEach { marker ->
            val checked = marker.uid in task.markers
            Pill(
                if (checked) "✓ ${marker.title}" else "${marker.title}: falta",
                if (checked) palette.success else palette.muted,
            )
        }
    }
    if (task.description.isNotBlank()) Description(task.description)
    if (task.children > 0) Small("${task.childrenDone} de ${task.children} filhas feitas", palette.muted)
    if (task.tags.isNotEmpty() || task.due != null) Footer(task, done)
}

@Composable
private fun Footer(task: TaskView, done: Boolean) {
    val palette = LocalPalette.current
    Wrapped {
        task.tags.forEach { Small("#$it", palette.info) }
        task.due?.let { due ->
            val color = when {
                due.overdue -> palette.danger
                done -> palette.muted
                else -> palette.warning
            }
            Pill(dueText(due), color)
        }
    }
}

@Composable
private fun Wrapped(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun Small(text: String, color: Color) {
    Text(text, color = color, style = MaterialTheme.typography.bodySmall)
}

/** The description without its blank lines, which would take the few lines a card has. */
private fun shortened(text: String) = text.lineSequence().filter { it.isNotBlank() }.joinToString("\n")

@Composable
private fun Description(text: String) {
    Text(
        shortened(text),
        style = MaterialTheme.typography.bodySmall,
        maxLines = SUMMARY_LINES,
        overflow = TextOverflow.Ellipsis,
    )
}
