/*
 * Filename: PairScreen.kt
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.sync.PairingInvite
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import kotlinx.coroutines.launch

private val QR_SIZE = 180.dp

/**
 * Pairing. The device that is already set up shows a short code, where it listens and a QR code; the new one types the
 * code (and picks the device from the nearby ones, or types the address) or reads the QR code with a camera.
 */
@Composable
fun PairScreen(model: SyncModel, scanQr: (suspend () -> String?)? = null) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Parear novo aparelho",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        model.message?.takeIf { model.failed }?.let { Notice(it, MaterialTheme.colorScheme.error) }
        InviteCard(model.invite)
        JoinCard(model, scanQr)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(model::back, Modifier.heightIn(min = TOUCH_TARGET).testTag("pair-cancel")) {
                Text("Cancelar")
            }
        }
    }
}

/** The device that is already set up: the code to type, where it listens and the QR code. */
@Composable
private fun InviteCard(invite: PairingInvite?) {
    val clipboard = LocalClipboardManager.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("No aparelho que já está configurado", style = MaterialTheme.typography.titleMedium)
            Text(
                "Digite este código no aparelho novo. Ele vale por 2 minutos e só pode ser usado uma vez.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (invite != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            invite.code,
                            Modifier.testTag("invite-code"),
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = FontFamily.Monospace,
                        )
                        Text(
                            "Endereço: ${invite.address}",
                            Modifier.testTag("invite-address"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            { clipboard.setText(AnnotatedString(invite.code)) },
                            Modifier.heightIn(min = TOUCH_TARGET).testTag("invite-copy"),
                        ) { Text("Copiar código") }
                    }
                    QrCode(invite.qrText, size = QR_SIZE)
                }
                Text(
                    "Ou leia o QR code com a câmera do outro aparelho.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The new device: the typed code and where to connect, or the QR code. */
@Composable
private fun JoinCard(model: SyncModel, scanQr: (suspend () -> String?)?) {
    val scope = rememberCoroutineScope()
    val status by model.status.collectAsState()
    var code by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("No aparelho novo", style = MaterialTheme.typography.titleMedium)
            if (scanQr != null) {
                Button(
                    { scope.launch { scanQr()?.let { model.pair(it) } } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("scan-qr"),
                ) { Text("Ler QR code") }
            }
            status.nearby.forEach { device ->
                OutlinedButton(
                    { address = "${device.address.host}:${device.address.port}" },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("nearby-${device.deviceId}"),
                ) { Text("${device.name} (${device.address.host})") }
            }
            OutlinedTextField(
                code,
                { code = it.take(MAX_TYPED) },
                Modifier.fillMaxWidth().testTag("pair-code"),
                label = { Text("Código do outro aparelho") },
                singleLine = true,
            )
            OutlinedTextField(
                address,
                { address = it },
                Modifier.fillMaxWidth().testTag("pair-address"),
                label = { Text("Endereço (IP:porta)") },
                singleLine = true,
            )
            Button(
                { scope.launch { model.pair(code, address) } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("pair-confirm"),
                enabled = code.isNotBlank() && address.isNotBlank() && !model.busy,
            ) { Text("Parear") }
        }
    }
}

private const val MAX_TYPED = 20
