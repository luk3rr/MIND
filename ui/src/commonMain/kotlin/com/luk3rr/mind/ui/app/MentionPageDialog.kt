/*
 * Filename: MentionPageDialog.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import com.luk3rr.mind.core.mentions.Mention
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TextButton

private const val MAX_DIGITS = 6

/** Asks for the page a mention of a book or of a PDF cites; left empty, it cites none. */
@Composable
internal fun MentionPageDialog(
    mentions: MentionsModel,
    mention: Mention,
    close: () -> Unit,
    changed: (Mention) -> Unit,
) {
    val target = mentions.index?.resolve(mention.ref)?.target ?: return
    var typed by remember(mention) { mutableStateOf(mention.page?.toString().orEmpty()) }
    val confirm = {
        changed(mention.copy(page = target.pageFor(typed.toIntOrNull())))
        close()
    }
    val label = target.pages?.let { "Página (1 a $it)" } ?: "Página"
    AlertDialog(
        onDismissRequest = close,
        title = { Text(target.name) },
        text = {
            OutlinedTextField(
                typed,
                { new -> typed = new.filter(Char::isDigit).take(MAX_DIGITS) },
                Modifier.testTag("mention-page-field"),
                label = { Text(label) },
                supportingText = { Text("Vazio: sem página.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                onConfirm = confirm,
            )
        },
        confirmButton = { Button(confirm, Modifier.testTag("mention-page-confirm")) { Text("Salvar") } },
        dismissButton = { TextButton(close) { Text("Cancelar") } },
    )
}
