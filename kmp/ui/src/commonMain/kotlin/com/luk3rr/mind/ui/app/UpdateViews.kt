/*
 * Filename: UpdateViews.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

private const val STAMP_CHARS = 16

/** Tells that a newer version was released, with its page; "Agora não" hides it for that version. */
@Composable
internal fun UpdateBanner() {
    val model = LocalUpdates.current ?: return
    val state = model.state ?: return
    val release = state.available ?: return
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("update-banner"),
    ) {
        Text("Nova versão ${release.version} disponível (você usa a ${state.current}).")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                scope.launch { model.openRelease() }
            }, Modifier.heightIn(min = TOUCH_TARGET).testTag("update-open")) {
                Text("Ver a nova versão")
            }
            TextButton({
                scope.launch { model.later() }
            }, Modifier.heightIn(min = TOUCH_TARGET).testTag("update-later")) {
                Text("Agora não")
            }
        }
        model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

/** The setting of the notice: on or off, the installed version and a check asked by the person. */
@Composable
internal fun UpdateCard(model: UpdateModel, canWrite: Boolean) {
    val state = model.state ?: return
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Atualizações", style = MaterialTheme.typography.titleMedium)
            Text("Versão instalada: ${state.current}", Modifier.testTag("update-current"))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    state.enabled,
                    { scope.launch { model.setEnabled(it) } },
                    Modifier.testTag("update-enabled"),
                    enabled = canWrite,
                )
                Text("Avisar quando houver uma nova versão")
            }
            Text(
                "Uma vez por dia o app consulta a página de versões do projeto no GitHub. " +
                    "Nada sobre você ou seus materiais é enviado.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                { scope.launch { model.checkNow() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("update-check"),
                enabled = !model.checking,
            ) { Text("Verificar agora") }
            val message = model.message
            if (message != null) {
                Text(message, Modifier.testTag("update-message"))
            } else {
                state.checkedAt?.let {
                    Text(
                        "Última verificação: ${it.take(STAMP_CHARS).replace('T', ' ')}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
