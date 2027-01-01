/*
 * Filename: AcervoFolder.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** First visit: no folder chosen yet. The folder is asked with the chooser of the system or typed. */
@Composable
internal fun FolderChoice(model: AcervoModel) {
    Card(Modifier.fillMaxWidth().testTag("acervo-choose")) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Text("Escolher pasta", style = MaterialTheme.typography.titleMedium)
            Text(
                "O Acervo mostra os livros de uma pasta do seu computador, com as pastas dentro dela. A escolha vale " +
                    "só neste aparelho; os arquivos nunca são alterados.",
            )
            FolderField(model, "") { }
        }
    }
}

@Composable
internal fun FolderField(model: AcervoModel, start: String, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val chooser = LocalFolderChooser.current
    var typed by remember { mutableStateOf(start) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        OutlinedTextField(
            typed,
            { typed = it },
            Modifier.fillMaxWidth().testTag("acervo-folder-field"),
            placeholder = { Text("Caminho da pasta") },
            singleLine = true,
            onConfirm = { scope.launch { if (model.choose(typed)) onDone() } },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            if (chooser != null) {
                OutlinedButton(
                    { scope.launch { chooser()?.let { typed = it } } },
                    Modifier.testTag("acervo-pick-folder"),
                ) { Text("Procurar…") }
            }
            Button(
                { scope.launch { if (model.choose(typed)) onDone() } },
                Modifier.testTag("acervo-use-folder"),
            ) { Text("Usar esta pasta") }
        }
    }
}

@Composable
internal fun ChangeFolderDialog(model: AcervoModel, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Mudar a pasta do Acervo") },
        text = { FolderField(model, model.root.orEmpty(), onClose) },
        confirmButton = {},
        dismissButton = { TextButton(onClose) { Text("Fechar") } },
    )
}
