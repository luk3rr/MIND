/*
 * Filename: DeleteMarkedDialog.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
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
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** Confirms that the marked materials are deleted, with what goes away with them. */
@Composable
internal fun DeleteMarkedDialog(marked: List<MaterialView>, model: BibliotecaModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var problem: String? by remember { mutableStateOf(null) }
    val count = materialsText(marked.size)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Apagar $count?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    "Apagar $count remove também ${chunksText(marked.sumOf { it.chunkCount })}. Os cards e as " +
                        "questões que vieram deles continuam, e isso não pode ser desfeito.",
                    Modifier.testTag("selection-delete-text"),
                )
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = model.deleteAll(marked.map { it.id })
                        if (problem == null) onClose()
                    }
                },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("selection-delete-confirm"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Apagar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}
