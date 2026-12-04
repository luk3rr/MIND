/*
 * Filename: QueueDialog.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** Where the queue is organized. */
@Composable
internal fun QueueDialog(model: PlanningModel) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = model::closeOrganizer,
        title = { Text("Organizar fila") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).testTag("queue-dialog"),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                model.plan?.queue?.forEachIndexed { index, subject -> Text("${index + 1}. ${subject.title}") }
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    OutlinedTextField(
                        title,
                        { title = it },
                        Modifier.weight(1f).testTag("subject-title"),
                        label = { Text("Novo assunto") },
                        placeholder = { Text("Matéria, idioma, projeto…") },
                        singleLine = true,
                    )
                    OutlinedButton(
                        { scope.launch { if (model.create(title)) title = "" } },
                        Modifier.testTag("subject-add"),
                        enabled = model.canWrite && title.isNotBlank(),
                    ) { Text("Adicionar") }
                }
                model.problem?.let {
                    Text(
                        it,
                        Modifier.fillMaxWidth().testTag("queue-problem"),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = { Button(model::closeOrganizer, Modifier.testTag("queue-close")) { Text("Fechar") } },
    )
}
