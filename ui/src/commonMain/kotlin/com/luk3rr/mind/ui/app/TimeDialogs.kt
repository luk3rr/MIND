/*
 * Filename: TimeDialogs.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.luk3rr.mind.core.contract.SessionInfo
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

private const val TIME_FIELD_LENGTH = 5
private const val SECONDS_PER_MINUTE = 60

@Composable
internal fun DeleteDialog(session: SessionInfo, model: TimeModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Apagar este intervalo?") },
        text = {
            Text(
                "${session.day}, ${formatClock(session.seconds)} de ${sourceLabel(session.source)}. " +
                    "Isso não pode ser desfeito.",
            )
        },
        confirmButton = {
            DangerButton(
                {
                    scope.launch {
                        model.deleteSession(session.id)
                        onClose()
                    }
                },
                modifier = Modifier.testTag("delete-confirm"),
                confirm = true,
            ) { Text("Apagar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

@Composable
internal fun SettingsDialog(
    data: TimeData,
    canWrite: Boolean,
    onSave: suspend (Int?, Int?, Int?, Boolean) -> String?,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var goal by remember { mutableStateOf(data.settings.dailyGoalMin.toString()) }
    var idle by remember { mutableStateOf(data.settings.idleSeconds.toString()) }
    var reading by remember {
        mutableStateOf((data.settings.readingIdleSeconds / SECONDS_PER_MINUTE).toString())
    }
    var auto by remember { mutableStateOf(data.settings.autoEnabled) }
    var error: String? by remember { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Ajustes do tempo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(goal, "Meta diária (min)") { goal = it }
                NumberField(reading, "Pausar a leitura após (min)") { reading = it }
                NumberField(idle, "Pausar cards e questões após (s)") { idle = it }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Switch(auto, { auto = it })
                    Text("Contar o tempo automaticamente")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        val g = goal.toIntOrNull()
                        val i = idle.toIntOrNull()
                        val r = reading.toIntOrNull()
                        error =
                            if (g == null || i == null || r == null) "Use só números." else onSave(g, i, r, auto)
                        if (error == null) onClose()
                    }
                },
                enabled = canWrite,
                modifier = Modifier.testTag("time-settings-save"),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

@Composable
private fun NumberField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, { onChange(it.take(TIME_FIELD_LENGTH)) }, label = { Text(label) }, singleLine = true)
}
