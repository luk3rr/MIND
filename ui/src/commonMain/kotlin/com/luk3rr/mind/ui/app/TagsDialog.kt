/*
 * Filename: TagsDialog.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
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
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TagPicker
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** The tags of the materials [ids]: those all of them have, those only some have, and a place to add one. */
@Composable
internal fun TagsDialog(ids: List<Int>, model: BibliotecaModel, onClose: () -> Unit) {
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
                problem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("tags-error"))
                }
            }
        },
        confirmButton = { Button(onClose, Modifier.testTag("tags-done")) { Text("Pronto") } },
    )
}
