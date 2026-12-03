/*
 * Filename: ConflictScreen.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.sync.KeepVersion
import com.luk3rr.mind.core.sync.PendingConflict
import com.luk3rr.mind.core.sync.SyncSummary
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import kotlinx.coroutines.launch

/** Both devices changed the workspace: the person chooses which version stays; the other becomes a safety copy. */
@Composable
fun ConflictScreen(model: SyncModel, conflict: PendingConflict, tzOffset: (Long) -> Int) {
    val status by model.status.collectAsState()
    val scope = rememberCoroutineScope()
    val other = status.devices.firstOrNull { it.deviceId == conflict.deviceId }?.name ?: "o outro aparelho"
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Conflito em \"${conflict.workspaceName}\"",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        Text(
            "Os dois aparelhos mudaram este workspace desde a última troca. Escolha qual versão manter; a outra fica " +
                "guardada como cópia de segurança.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        model.message?.takeIf { model.failed }?.let { Notice(it, MaterialTheme.colorScheme.error) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Version(
                "${status.deviceName} (este)",
                countsText(conflict.localSummary, conflict.localVector.counters.values.sum()),
                "Manter esta versão",
                "keep-local",
                Modifier.weight(1f),
            ) { scope.launch { model.resolve(conflict, KeepVersion.LOCAL) } }
            Version(
                other,
                countsText(conflict.remoteSummary, conflict.remoteVector.counters.values.sum()),
                "Manter a de $other",
                "keep-remote",
                Modifier.weight(1f),
            ) { scope.launch { model.resolve(conflict, KeepVersion.REMOTE) } }
        }
        Text(
            "Conflito notado às ${clockOf(conflict.detectedAtMs, tzOffset)}.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(model::back, Modifier.heightIn(min = TOUCH_TARGET).testTag("conflict-later")) {
            Text("Decidir depois")
        }
    }
}

@Composable
private fun Version(
    device: String,
    counts: String,
    label: String,
    tag: String,
    modifier: Modifier,
    onKeep: () -> Unit,
) {
    Card(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(device, style = MaterialTheme.typography.titleMedium)
            Text(counts, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onKeep, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text(label) }
        }
    }
}

/** What a side holds, when it said so; otherwise only how many changes it registered. */
private fun countsText(summary: SyncSummary?, changes: Long): String = summary
    ?.let { "${it.cards} cards · ${it.questions} questões · ${it.attempts} tentativas" }
    ?: "$changes alterações registradas"
