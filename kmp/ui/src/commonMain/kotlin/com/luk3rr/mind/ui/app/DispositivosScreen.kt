/*
 * Filename: DispositivosScreen.kt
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.sync.DeviceView
import com.luk3rr.mind.core.sync.PendingConflict
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

private const val MINUTES_PER_DAY = 1_440L
private const val MS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60L

/** The time of day (`10:42`) of an instant, for "última troca". */
internal fun clockOf(epochMs: Long, tzOffset: (Long) -> Int): String {
    val minutes = (epochMs / MS_PER_MINUTE - tzOffset(epochMs)).mod(MINUTES_PER_DAY)
    return "%02d:%02d".format(minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
}

/** The devices this one paired with: turn synchronization on, pair, choose what goes where, exchange, resolve. */
@Composable
fun DispositivosScreen(model: SyncModel, tzOffset: (Long) -> Int, canScan: Boolean = false) {
    val status by model.status.collectAsState()
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Dispositivos",
                Modifier.weight(1f).testTag(SCREEN_TITLE_TAG),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text("Sincronização", Modifier.padding(end = 8.dp))
            Switch(status.enabled, { scope.launch { model.setEnabled(it) } }, Modifier.testTag("sync-switch"))
        }
        Text(
            "Este aparelho: ${status.deviceName}. A porta de rede só fica aberta enquanto a sincronização está ligada.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        model.message?.let {
            Notice(it, if (model.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
        if (!status.enabled) {
            Disabled(model, scope)
        } else {
            status.conflicts.forEach { Conflict(it, status.devices, model) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Aparelhos pareados", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Button(
                    { scope.launch { model.showPairing() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("sync-pair-new"),
                ) { Text(if (canScan) "Parear novo" else "Parear novo") }
            }
            if (status.devices.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Text("Nenhum aparelho pareado ainda.", Modifier.padding(16.dp).testTag("sync-no-devices"))
                }
            }
            status.devices.forEach { Device(it, model, tzOffset, scope) }
        }
    }
}

@Composable
private fun Disabled(model: SyncModel, scope: kotlinx.coroutines.CoroutineScope) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Sincronização desligada: este aparelho não abre nenhuma porta de rede.",
                Modifier.testTag("sync-off"),
            )
            Button(
                { scope.launch { model.setEnabled(true) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("sync-enable"),
            ) { Text("Ligar a sincronização") }
        }
    }
}

@Composable
private fun Conflict(conflict: PendingConflict, devices: List<DeviceView>, model: SyncModel) {
    val device = devices.firstOrNull { it.deviceId == conflict.deviceId }?.name ?: "outro aparelho"
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Conflito em \"${conflict.workspaceName}\": os dois aparelhos mudaram (este e $device).",
                Modifier.weight(1f),
                color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton(
                { model.openConflict(conflict) },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("conflict-open-${conflict.syncId}"),
            ) { Text("Resolver") }
        }
    }
}

@Composable
private fun Device(
    device: DeviceView,
    model: SyncModel,
    tzOffset: (Long) -> Int,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    var forgetting by remember(device.deviceId) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().testTag("device-${device.deviceId}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val last = device.lastSyncAtMs?.let { "última troca ${clockOf(it, tzOffset)}" } ?: "ainda sem troca"
            Text(device.name, style = MaterialTheme.typography.titleMedium)
            Text(
                (if (device.online) "● online" else "○ offline") + " · $last",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            device.problem?.let {
                Notice(
                    "A última troca falhou às ${clockOf(it.atMs, tzOffset)}: ${it.message}",
                    MaterialTheme.colorScheme.error,
                    Modifier.testTag("device-problem-${device.deviceId}"),
                )
            }
            device.workspaces.forEach { link ->
                LabeledCheck(
                    "Enviar e receber \"${link.name}\"",
                    link.linked,
                    "link-${device.deviceId}-${link.workspaceId}",
                ) {
                    scope.launch { model.link(device.deviceId, link.workspaceId, link.syncId, it) }
                }
            }
            device.available.forEach { remote ->
                LabeledCheck("Receber \"${remote.name}\" deste aparelho", remote.linked, "receive-${remote.syncId}") {
                    scope.launch { model.link(device.deviceId, null, remote.syncId, it) }
                }
            }
            if (!device.online) AddressRow(device, model, scope)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    { scope.launch { model.syncNow(device.deviceId) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("sync-now-${device.deviceId}"),
                    enabled = !model.busy,
                ) { Text("Sincronizar agora") }
                OutlinedButton(
                    { forgetting = true },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("forget-${device.deviceId}"),
                ) { Text("Esquecer") }
            }
        }
    }
    if (forgetting) {
        ForgetDialog(device.name, onDismiss = { forgetting = false }) {
            forgetting = false
            scope.launch { model.forget(device.deviceId) }
        }
    }
}

@Composable
private fun ForgetDialog(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Esquecer $name?") },
        text = {
            Text(
                "Este aparelho deixa de trocar dados com ele. Os dados já recebidos continuam aqui. " +
                    "Para voltar a sincronizar será preciso parear de novo.",
            )
        },
        confirmButton = { Button(onConfirm, Modifier.testTag("forget-confirm")) { Text("Esquecer") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun LabeledCheck(label: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.heightIn(min = TOUCH_TARGET), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onChange, Modifier.testTag(tag))
        Text(label)
    }
}

@Composable
private fun AddressRow(device: DeviceView, model: SyncModel, scope: kotlinx.coroutines.CoroutineScope) {
    var host by remember(device.deviceId) { mutableStateOf("") }
    var port by remember(device.deviceId) { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            host,
            { host = it },
            Modifier.weight(2f).testTag("address-host-${device.deviceId}"),
            label = { Text("Endereço IP") },
            singleLine = true,
        )
        OutlinedTextField(
            port,
            { port = it.filter(Char::isDigit) },
            Modifier.weight(1f).testTag("address-port-${device.deviceId}"),
            label = { Text("Porta") },
            singleLine = true,
        )
        OutlinedButton(
            { scope.launch { model.addAddress(device.deviceId, host, port) } },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("address-save-${device.deviceId}"),
            enabled = host.isNotBlank() && port.isNotBlank(),
        ) { Text("Salvar") }
    }
}
