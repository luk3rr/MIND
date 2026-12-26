/*
 * Filename: MarkerDialog.kt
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
import com.luk3rr.mind.core.planning.MarkerView
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** Where the categories of tasks (markers, in the code) are organized, for the whole planning. */
@Composable
internal fun MarkerDialog(model: PlanningModel, organizer: MarkerOrganizer) {
    val markers = model.plan?.markers.orEmpty()
    val leaving = markers.firstOrNull { it.uid == organizer.deleting }
    if (leaving != null) DeleteMarkerDialog(model, organizer, leaving) else MarkerList(model, organizer, markers)
}

@Composable
private fun MarkerList(model: PlanningModel, organizer: MarkerOrganizer, markers: List<MarkerView>) {
    val scope = rememberCoroutineScope()
    val names = remember(organizer) { NameDrafts(model.boards::renameMarker) }
    // A name that is refused keeps the dialog open, so that it is not lost without a word.
    val close: () -> Unit = {
        scope.launch { if (names.saveAll(markers.map { it.uid to it.title })) model.boards.closeMarkers() }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Categorias") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).testTag("marker-dialog"),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                Text(
                    "Valem para todo o planejamento. Apagar uma categoria a tira de todas as tarefas.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                markers.forEachIndexed { index, marker ->
                    MarkerLine(model, organizer, names, marker, index > 0, index < markers.lastIndex)
                    HorizontalDivider()
                }
                NewMarker(model)
                Problem(model, "marker-problem")
            }
        },
        confirmButton = { TextButton(close, Modifier.testTag("marker-close")) { Text("Fechar") } },
    )
}

@Composable
private fun MarkerLine(
    model: PlanningModel,
    organizer: MarkerOrganizer,
    names: NameDrafts,
    marker: MarkerView,
    canGoUp: Boolean,
    canGoDown: Boolean,
) {
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        NameField(names, marker.uid, marker.title, "marker-name-${marker.uid}", model.plan?.writable == true)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                { scope.launch { model.boards.moveMarker(marker.uid, up = true) } },
                Modifier.testTag("marker-up-${marker.uid}"),
                enabled = model.canWrite && canGoUp,
            ) { Text("↑") }
            OutlinedButton(
                { scope.launch { model.boards.moveMarker(marker.uid, up = false) } },
                Modifier.testTag("marker-down-${marker.uid}"),
                enabled = model.canWrite && canGoDown,
            ) { Text("↓") }
            DangerButton(
                { organizer.deleting = marker.uid },
                Modifier.testTag("marker-delete-${marker.uid}"),
                enabled = model.canWrite,
            ) { Text("Apagar") }
        }
    }
}

@Composable
private fun NewMarker(model: PlanningModel) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    val add: () -> Unit = { scope.launch { if (model.boards.addMarker(title)) title = "" } }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        OutlinedTextField(
            title,
            { title = it },
            Modifier.weight(1f).testTag("marker-title"),
            label = { Text("Nova categoria") },
            placeholder = { Text("Leitura, Projeto…") },
            singleLine = true,
            onConfirm = add.takeIf { model.canWrite && title.isNotBlank() },
        )
        OutlinedButton(
            add,
            Modifier.testTag("marker-add"),
            enabled = model.canWrite && title.isNotBlank(),
        ) { Text("Adicionar") }
    }
}

@Composable
private fun DeleteMarkerDialog(model: PlanningModel, organizer: MarkerOrganizer, marker: MarkerView) {
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { organizer.deleting = null },
        title = { Text("Apagar a categoria ${marker.title}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text("Ela sai de todas as tarefas.")
                Problem(model, "marker-problem")
            }
        },
        confirmButton = {
            DangerButton(
                { scope.launch { model.boards.deleteMarker() } },
                Modifier.testTag("marker-delete-confirm"),
                enabled = model.canWrite,
                confirm = true,
            ) { Text("Apagar categoria") }
        },
        dismissButton = {
            TextButton({ organizer.deleting = null }, Modifier.testTag("marker-delete-cancel")) { Text("Cancelar") }
        },
    )
}
