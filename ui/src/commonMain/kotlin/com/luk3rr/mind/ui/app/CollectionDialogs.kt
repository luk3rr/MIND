/*
 * Filename: CollectionDialogs.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import com.luk3rr.mind.core.collections.CollectionView
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

@Composable
internal fun CollectionDialog(action: CollectionAction, model: CollectionsModel, onClose: () -> Unit) {
    when (action) {
        CollectionAction.New -> CollectionNameDialog("Nova coleção", "", "Criar", onClose) { model.create(it) }

        is CollectionAction.Rename ->
            CollectionNameDialog("Renomear coleção", action.collection.name, "Salvar", onClose) {
                model.rename(action.collection.uid, it)
            }

        is CollectionAction.Delete -> DeleteCollectionDialog(action.collection, model, onClose)

        is CollectionAction.Assign -> AssignDialog(action.workspace, model, onClose)
    }
}

@Composable
private fun CollectionProblem(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("collection-error"))
}

/** A dialog with one line, the name of a collection; the reason it was refused shows under the field. */
@Composable
private fun CollectionNameDialog(
    title: String,
    initial: String,
    confirm: String,
    onClose: () -> Unit,
    submit: suspend (String) -> String?,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial) }
    var problem: String? by remember { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                OutlinedTextField(
                    name,
                    {
                        name = it
                        problem = null
                    },
                    Modifier.fillMaxWidth().testTag("collection-name"),
                    label = { Text("Nome") },
                    singleLine = true,
                )
                problem?.let { CollectionProblem(it) }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = submit(name)
                        if (problem == null) onClose()
                    }
                },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("collection-confirm"),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

private fun deleteNote(collection: CollectionView): String {
    val count = collection.workspaceIds.size
    val kept = when (count) {
        0 -> "Ela está vazia."
        1 -> "O workspace dela continua como está, sem esta coleção."
        else -> "Os $count workspaces dela continuam como estão, sem esta coleção."
    }
    return "Apagar “${collection.name}” remove só a coleção. $kept Isso não pode ser desfeito."
}

@Composable
private fun DeleteCollectionDialog(collection: CollectionView, model: CollectionsModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var problem: String? by remember { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Apagar coleção") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(deleteNote(collection))
                problem?.let { CollectionProblem(it) }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = model.delete(collection.uid)
                        if (problem == null) onClose()
                    }
                },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("collection-delete-confirm"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Apagar coleção") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

/** The collections a workspace is in, as boxes to mark, and a name to make a new one that is marked at once. */
@Composable
private fun AssignDialog(workspace: WorkspaceInfo, model: CollectionsModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val view = model.view
    var marked by remember { mutableStateOf(view.of(workspace.id).map { it.uid }.toSet()) }
    var name by remember { mutableStateOf("") }
    var problem: String? by remember { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Coleções de ${workspace.name}") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                Text("Marque as coleções em que o workspace está. Ele pode estar em várias, ou em nenhuma.")
                view.collections.forEach { collection ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            collection.uid in marked,
                            { on -> marked = if (on) marked + collection.uid else marked - collection.uid },
                            Modifier.testTag("assign-${collection.uid}"),
                        )
                        Text(collection.name)
                    }
                }
                OutlinedTextField(
                    name,
                    {
                        name = it
                        problem = null
                    },
                    Modifier.fillMaxWidth().testTag("collection-name"),
                    label = { Text("Nova coleção (opcional)") },
                    singleLine = true,
                )
                problem?.let { CollectionProblem(it) }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = model.setMembership(workspace.id, marked)
                        if (problem == null && name.isNotBlank()) problem = model.createAndAssign(workspace.id, name)
                        if (problem == null) onClose()
                    }
                },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("assign-confirm"),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}
