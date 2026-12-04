/*
 * Filename: PracticeSettingsDialog.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.FeedbackMode
import com.luk3rr.mind.core.contract.PracticeSettingsInfo
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

private val MODES =
    listOf(
        Triple(FeedbackMode.IMMEDIATE, "Imediato (padrão)", "O gabarito aparece assim que você responde."),
        Triple(
            FeedbackMode.BLOCK,
            "Ao fim do bloco",
            "Você responde um bloco de questões e vê o gabarito e os comentários no fim.",
        ),
        Triple(FeedbackMode.NEXT_DAY, "No dia seguinte", "O gabarito é liberado na virada do dia de estudo."),
    )

/** The practices of the workspace: when the correction shows, whether to ask the confidence, mixing the topics. */
@Composable
internal fun PracticeSettingsDialog(
    current: PracticeSettingsInfo,
    canWrite: Boolean,
    onSave: suspend (FeedbackMode, Boolean, Boolean) -> String?,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(current.feedback) }
    var confidence by remember { mutableStateOf(current.confidence) }
    var interleave by remember { mutableStateOf(current.interleave) }
    var problem: String? by remember { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Práticas de estudo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Escolha como as questões e as filas de estudo se comportam neste workspace. " +
                        "Os padrões mantêm o comportamento de sempre.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Feedback das questões")
                MODES.forEach { (value, label, hint) ->
                    OutlinedButton(
                        { mode = value },
                        Modifier.fillMaxWidth().heightIn(min = TOUCH_TARGET).testTag("mode-${value.name}"),
                        border = BorderStroke(
                            if (mode == value) 2.dp else 1.dp,
                            if (mode == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        ),
                    ) { Text("$label: $hint") }
                }
                ToggleRow("Perguntar a confiança antes de responder", confidence, "toggle-confidence") {
                    confidence = it
                }
                ToggleRow("Misturar tópicos por padrão", interleave, "toggle-interleave") { interleave = it }
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = onSave(mode, confidence, interleave)
                        if (problem == null) onClose()
                    }
                },
                enabled = canWrite,
                modifier = Modifier.heightIn(min = TOUCH_TARGET).testTag("practice-settings-save"),
            ) { Text("Salvar práticas") }
        },
        dismissButton = {
            Row {
                TextButton({
                    mode = FeedbackMode.IMMEDIATE
                    confidence = false
                    interleave = false
                }) { Text("Restaurar padrões") }
                TextButton(onClose) { Text("Cancelar") }
            }
        },
    )
}

@Composable
private fun ToggleRow(label: String, value: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.heightIn(min = TOUCH_TARGET),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Switch(value, onChange, Modifier.testTag(tag))
        Text(label)
    }
}
