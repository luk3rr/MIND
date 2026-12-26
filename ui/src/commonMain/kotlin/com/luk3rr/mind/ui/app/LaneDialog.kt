/*
 * Filename: LaneDialog.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** Where the lanes of a subject are organized: names, states, order, and what is added or deleted. */
@Composable
internal fun LaneDialog(model: PlanningModel, organizer: LaneOrganizer) {
    val subject = model.plan?.subject(organizer.subjectUid) ?: return
    val leaving = subject.lanes.firstOrNull { it.uid == organizer.deleting }
    if (leaving != null) {
        DeleteLaneDialog(model, organizer, subject, leaving)
    } else {
        LaneList(model, organizer, subject)
    }
}

@Composable
private fun LaneList(model: PlanningModel, organizer: LaneOrganizer, subject: SubjectView) {
    val scope = rememberCoroutineScope()
    val names = remember(organizer) { NameDrafts(model.boards::renameLane) }
    // A name that is refused keeps the dialog open, so that it is not lost without a word.
    val close: () -> Unit = {
        scope.launch { if (names.saveAll(subject.lanes.map { it.uid to it.title })) model.boards.close() }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Raias de ${subject.title}") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).testTag("lane-dialog"),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                subject.lanes.forEachIndexed { index, lane ->
                    LaneLine(model, organizer, names, lane, index, subject.lanes.lastIndex)
                    HorizontalDivider()
                }
                if (subject.lanes.size > 1 && subject.tasks.isNotEmpty()) Destination(model, organizer, subject)
                NewLaneLine(model, subject.uid)
                Problem(model, "lane-problem")
            }
        },
        confirmButton = { TextButton(close, Modifier.testTag("lane-close")) { Text("Fechar") } },
    )
}

@Composable
private fun LaneLine(
    model: PlanningModel,
    organizer: LaneOrganizer,
    names: NameDrafts,
    lane: LaneView,
    index: Int,
    last: Int,
) {
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        NameField(names, lane.uid, lane.title, "lane-name-${lane.uid}", model.plan?.writable == true)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Chooser(
                "lane-state-${lane.uid}",
                "Estado",
                stateName(lane.state),
                LaneState.entries.map { state ->
                    Choice(stateName(state)) { scope.launch { model.boards.setState(lane.uid, state) } }
                },
                model.canWrite,
            )
            OutlinedButton(
                { scope.launch { model.boards.moveLane(lane.uid, up = true) } },
                Modifier.testTag("lane-up-${lane.uid}"),
                enabled = model.canWrite && index > 0,
            ) { Text("↑") }
            OutlinedButton(
                { scope.launch { model.boards.moveLane(lane.uid, up = false) } },
                Modifier.testTag("lane-down-${lane.uid}"),
                enabled = model.canWrite && index < last,
            ) { Text("↓") }
            DangerButton(
                { organizer.deleting = lane.uid },
                Modifier.testTag("lane-delete-${lane.uid}"),
                // A subject keeps at least one lane.
                enabled = model.canWrite && last > 0,
            ) { Text("Apagar") }
        }
    }
}

@Composable
private fun Destination(model: PlanningModel, organizer: LaneOrganizer, subject: SubjectView) {
    val chosen = subject.lanes.firstOrNull { it.uid == organizer.destinationUid } ?: subject.lanes.first()
    // The label stands above the box, which is too narrow to hold both.
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text("Ao apagar uma raia com tarefas", style = MaterialTheme.typography.bodySmall)
        Chooser(
            "lane-destination",
            "Mover para",
            chosen.title,
            subject.lanes.map { lane -> Choice(lane.title) { organizer.destinationUid = lane.uid } },
            model.canWrite,
        )
    }
}

@Composable
private fun NewLaneLine(model: PlanningModel, subjectUid: String) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    val add: () -> Unit = { scope.launch { if (model.boards.addLane(subjectUid, title)) title = "" } }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        OutlinedTextField(
            title,
            { title = it },
            Modifier.weight(1f).testTag("lane-title"),
            label = { Text("Nova raia") },
            singleLine = true,
            onConfirm = add.takeIf { model.canWrite && title.isNotBlank() },
        )
        OutlinedButton(
            add,
            Modifier.testTag("lane-add"),
            enabled = model.canWrite && title.isNotBlank(),
        ) { Text("Adicionar raia") }
    }
}

/** What happens to the tasks of a lane being deleted, in words. */
internal fun laneDeletionText(tasks: Int, destination: String?): String = when {
    tasks == 0 -> "A raia não tem tarefas."
    tasks == 1 -> "A tarefa dela vai para $destination."
    else -> "As $tasks tarefas dela vão para $destination."
}

@Composable
private fun DeleteLaneDialog(model: PlanningModel, organizer: LaneOrganizer, subject: SubjectView, lane: LaneView) {
    val scope = rememberCoroutineScope()
    val destination = model.boards.destination(subject.lanes, lane.uid)
    AlertDialog(
        onDismissRequest = { organizer.deleting = null },
        title = { Text("Apagar a raia ${lane.title}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(laneDeletionText(lane.tasks.size, destination?.title), Modifier.testTag("lane-delete-text"))
                Problem(model, "lane-problem")
            }
        },
        confirmButton = {
            DangerButton(
                { scope.launch { model.boards.deleteLane(subject.lanes) } },
                Modifier.testTag("lane-delete-confirm"),
                enabled = model.canWrite,
                confirm = true,
            ) { Text("Apagar raia") }
        },
        dismissButton = {
            TextButton({ organizer.deleting = null }, Modifier.testTag("lane-delete-cancel")) { Text("Cancelar") }
        },
    )
}
