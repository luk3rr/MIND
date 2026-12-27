/*
 * Filename: DispositivosScreen.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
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
import com.luk3rr.mind.core.sync.LiveState
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.withLetters
import com.luk3rr.mind.ui.theme.LocalPalette
import kotlinx.coroutines.launch

private const val MINUTES_PER_DAY = 1_440L
private const val MS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60L

/** The time of day (`10:42`) of an instant, for "última troca". */
internal fun clockOf(epochMs: Long, tzOffset: (Long) -> Int): String {
    val minutes = (epochMs / MS_PER_MINUTE - tzOffset(epochMs)).mod(MINUTES_PER_DAY)
    return "%02d:%02d".format(minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
}

/** The devices this one paired with: turn synchronization on, pair, choose what goes where, exchange. */
private val ACTIONS_LINE = 360.dp

@Composable
fun DispositivosScreen(model: SyncModel, tzOffset: (Long) -> Int, workspaceId: Int? = null) {
    val status by model.status.collectAsState()
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Header(status.enabled, model, workspaceId, scope)
        Text(
            "Este aparelho: ${status.deviceName}. A porta de rede só fica aberta enquanto a sincronização está ligada.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (status.enabled) OwnAddress(status.address)
        model.message?.let {
            Notice(it, if (model.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
        if (!status.enabled) {
            Disabled(model, scope)
        } else {
            LiveRow(status.live, model, scope)
            val files by model.api.files.collectAsState()
            FilesPanel(files, status.live)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Aparelhos pareados", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Button(
                    { scope.launch { model.showPairing() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("sync-pair-new"),
                ) { Text("Parear novo") }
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

/** What to type on another device when it does not find this one by itself. */
@Composable
private fun OwnAddress(address: PeerAddress?) {
    val text = address?.let { "Endereço deste aparelho: IP ${it.host} · porta ${it.port}" }
        ?: "Este aparelho não está numa rede local agora: conecte-o a um Wi-Fi ou cabo."
    SelectionContainer { Text(text, Modifier.testTag("sync-own-address")) }
}

/** The title with what is switched or opened from here; in a narrow window they go to a line of their own. */
@Composable
private fun Header(enabled: Boolean, model: SyncModel, workspaceId: Int?, scope: kotlinx.coroutines.CoroutineScope) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Dispositivos",
            Modifier.testTag(SCREEN_TITLE_TAG),
            style = MaterialTheme.typography.headlineMedium,
        )
        // Where they do not fit beside the title, they take the next line whole.
        FlowRow(
            Modifier.widthIn(min = ACTIONS_LINE.withLetters()),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                { scope.launch { model.openLost(workspaceId) } },
                Modifier.heightIn(min = TOUCH_TARGET).padding(end = 8.dp).testTag("sync-lost"),
            ) { Text("Versões substituídas") }
            TextButton(
                { scope.launch { model.openHistory() } },
                Modifier.heightIn(min = TOUCH_TARGET).padding(end = 8.dp).testTag("sync-history"),
            ) { Text("Histórico") }
            // The label never parts from its switch.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sincronização", Modifier.padding(end = 8.dp))
                Switch(enabled, { scope.launch { model.setEnabled(it) } }, Modifier.testTag("sync-switch"))
            }
        }
    }
}

/** The state of the exchange that happens by itself, and what pauses it or does it right now. */
@Composable
private fun LiveRow(live: LiveState, model: SyncModel, scope: kotlinx.coroutines.CoroutineScope) {
    val palette = LocalPalette.current
    val paused = live == LiveState.PAUSED
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        when (live) {
            LiveState.PAUSED -> Pill("❚❚ Pausada", palette.warning, Modifier.testTag("live-state"))
            LiveState.NO_PEER -> Pill("○ Sem aparelho por perto", palette.info, Modifier.testTag("live-state"))
            LiveState.FAILING -> Pill("● Com falha", MaterialTheme.colorScheme.error, Modifier.testTag("live-state"))
            else -> Pill("● Ao vivo", palette.success, Modifier.testTag("live-state"))
        }
        Spacer(Modifier.weight(1f))
        if (paused) {
            Button(
                { scope.launch { model.setPaused(false) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("live-resume"),
            ) { Text("Retomar") }
        } else {
            OutlinedButton(
                { scope.launch { model.setPaused(true) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("live-pause"),
            ) { Text("Pausar") }
        }
        OutlinedButton(
            { scope.launch { model.syncNow(null) } },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("sync-now-all"),
            enabled = !model.busy,
        ) { Text("Sincronizar agora") }
    }
    if (paused) {
        Text(
            "Pausada: nada é avisado nem trocado sozinho, nem ao achar um aparelho. " +
                "Use \"Sincronizar agora\" ou retome.",
            Modifier.testTag("live-paused-note"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
            Text(
                "Todos os workspaces, o planejamento, as coleções e o Acervo são trocados com todo aparelho pareado. " +
                    "Um workspace apagado num aparelho é apagado nos outros, que guardam antes um backup dele.",
                Modifier.testTag("device-shares-all-${device.deviceId}"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!device.online) AddressRow(device, model, scope)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    { scope.launch { model.syncNow(device.deviceId) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("sync-now-${device.deviceId}"),
                    enabled = !model.busy,
                ) { Text("Sincronizar agora") }
                DangerButton(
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
        confirmButton = {
            DangerButton(onConfirm, Modifier.testTag("forget-confirm"), confirm = true) { Text("Esquecer") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

@Composable
internal fun LabeledCheck(label: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.heightIn(min = TOUCH_TARGET), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onChange, Modifier.testTag(tag))
        Text(label)
    }
}

@Composable
private fun AddressRow(device: DeviceView, model: SyncModel, scope: kotlinx.coroutines.CoroutineScope) {
    // Starts with what is known, so the person sees what was tried and corrects only what changed.
    var host by remember(device.deviceId, device.address) { mutableStateOf(device.address?.host.orEmpty()) }
    var port by remember(device.deviceId, device.address) { mutableStateOf(device.address?.port?.toString().orEmpty()) }
    Text(
        "Se ele não aparecer sozinho, digite o IP e a porta que a tela Dispositivos dele mostra.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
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
