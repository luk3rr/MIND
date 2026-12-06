/*
 * Filename: FolderDialogs.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.FolderView
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.PanelRow
import com.luk3rr.mind.ui.controls.TagPicker
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

@Composable
internal fun FolderDialog(action: FolderAction, model: BibliotecaModel, onClose: () -> Unit) {
    when (action) {
        FolderAction.New -> NameDialog("Nova pasta", "", "Criar", onClose) { model.createFolder(it) }

        is FolderAction.Rename -> NameDialog("Renomear pasta", action.folder.name, "Salvar", onClose) {
            model.renameFolder(action.folder.id, it)
        }

        is FolderAction.Delete -> DeleteFolderDialog(action.folder, model, onClose)

        is FolderAction.Move -> MoveDialog(action.ids, model, onClose)

        is FolderAction.Tags -> TagsDialog(action.ids, model, onClose)
    }
}

/** A dialog with one line, the name of a folder; the reason it was refused shows under the field. */
@Composable
private fun NameDialog(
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
                    Modifier.fillMaxWidth().testTag("folder-name"),
                    label = { Text("Nome") },
                    singleLine = true,
                )
                problem?.let { Problem(it, "folder-error") }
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
                Modifier.testTag("folder-confirm"),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

@Composable
private fun Problem(text: String, tag: String) {
    Text(text, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(tag))
}

@Composable
private fun DeleteFolderDialog(folder: FolderView, model: BibliotecaModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var problem: String? by remember { mutableStateOf(null) }
    val note = if (folder.materialCount == 0) {
        "Apagar “${folder.name}” remove a pasta, que está vazia."
    } else {
        "Apagar “${folder.name}” remove só a pasta. ${materialsText(folder.materialCount)} dela " +
            "voltam para “Sem pasta”, com as tags que têm. Isso não pode ser desfeito."
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Apagar pasta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(note)
                problem?.let { Problem(it, "folder-error") }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = model.deleteFolder(folder.id)
                        if (problem == null) onClose()
                    }
                },
                Modifier.testTag("folder-delete-confirm"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Apagar pasta") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

/** "Sem pasta" and each folder as a line to choose; [chosen] is the folder id, `null` for no folder. */
@Composable
private fun Destinations(folders: List<FolderView>, chosen: Int?, creating: Boolean, choose: (Int?) -> Unit) {
    PanelRow(MaterialFilterState.NO_FOLDER, !creating && chosen == null, "move-none", { choose(null) })
    folders.forEach { folder ->
        PanelRow(
            folder.name,
            !creating && chosen == folder.id,
            "move-folder-${folder.id}",
            { choose(folder.id) },
            end = folder.materialCount.toString(),
        )
    }
}

/** Where to put the materials: no folder, one that exists or a new one made on the spot. */
@Composable
private fun MoveDialog(ids: List<Int>, model: BibliotecaModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var folderId: Int? by remember { mutableStateOf(null) }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var problem: String? by remember { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Mover ${materialsText(ids.size)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text("Escolha a pasta de destino. O material fica em uma só pasta.")
                Destinations(model.narrowing.folders, folderId.takeUnless { creating }, creating) {
                    creating = false
                    folderId = it
                }
                PanelRow("+ Nova pasta e mover", creating, "move-new", { creating = true })
                if (creating) {
                    OutlinedTextField(
                        name,
                        {
                            name = it
                            problem = null
                        },
                        Modifier.fillMaxWidth().testTag("folder-name"),
                        label = { Text("Nome") },
                        singleLine = true,
                    )
                }
                problem?.let { Problem(it, "folder-error") }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = model.move(ids, folderId.takeUnless { creating }, name.takeIf { creating })
                        if (problem == null) onClose()
                    }
                },
                Modifier.testTag("move-confirm"),
            ) { Text("Mover") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

/**
 * The tags of one material or of several: what all of them have comes as the tags of the thing, what only some have
 * is listed apart, and a tag added goes to all of them. Each change is made at once.
 */
@Composable
private fun TagsDialog(ids: List<Int>, model: BibliotecaModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }
    var problem: String? by remember { mutableStateOf(null) }
    val chosen = model.materials.filter { it.id in ids }
    val all = chosen.firstOrNull()?.tags.orEmpty().filter { tag ->
        chosen.all { material -> material.tags.any { it.equals(tag, true) } }
    }
    val some = chosen.flatMap {
        it.tags
    }.distinctBy { it.lowercase() }.filter { tag -> all.none { it.equals(tag, true) } }
    fun change(add: List<String>, remove: List<String>) {
        scope.launch {
            problem = model.changeTags(ids, add, remove)
            if (problem == null) typed = ""
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(if (chosen.size == 1) "Tags de “${chosen.first().title}”" else "Tags de ${materialsText(chosen.size)}")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                TagPicker(
                    selected = all,
                    known = model.narrowing.tags,
                    typed = typed,
                    onTyped = {
                        typed = it
                        problem = null
                    },
                    onAdd = { change(listOf(it), emptyList()) },
                    onRemove = { change(emptyList(), listOf(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "material",
                )
                if (some.isNotEmpty()) {
                    Text("Só em alguns (× tira de todos)", style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        some.forEachIndexed { index, tag ->
                            OutlinedButton({
                                change(emptyList(), listOf(tag))
                            }, Modifier.testTag("material-some-$index")) {
                                Text("#$tag ×")
                            }
                        }
                    }
                }
                problem?.let { Problem(it, "tags-error") }
            }
        },
        confirmButton = { Button(onClose, Modifier.testTag("tags-done")) { Text("Pronto") } },
    )
}
