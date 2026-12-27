/*
 * Filename: FirstRunScreen.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

private val READABLE_WIDTH = 560.dp

/** The first thing on an empty data folder: get the data of another device, or start from nothing. */
@Composable
fun WelcomeScreen(model: AppModel) {
    val scope = rememberCoroutineScope()
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(24.dp).widthIn(max = READABLE_WIDTH),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("MIND", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag(SCREEN_TITLE_TAG))
        Text("Como você quer começar?", Modifier.testTag("folder-empty"))
        model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (model.canSync) {
            StartOption(
                "Já uso o MIND em outro aparelho",
                "Traga para cá os workspaces, o plano e o acervo pela rede local.",
            ) {
                Button(
                    { scope.launch { model.connectDevice() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("welcome-sync"),
                ) { Text("Sincronizar com outro aparelho") }
            }
        }
        StartOption("Primeira vez", "Comece vazio neste aparelho.") {
            OutlinedButton(
                { scope.launch { model.startFolder() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("folder-start"),
            ) { Text("Começar do zero") }
        }
        // The tablet keeps its data in a folder of its own, so there is nothing to choose unless it was typed.
        if (LocalFolderChooser.current != null || model.openedByHand) {
            TextButton(
                model::chooseAnotherFolder,
                Modifier.heightIn(min = TOUCH_TARGET).testTag("welcome-folder"),
            ) { Text("Usar outra pasta de dados...") }
        }
    }
}

@Composable
private fun StartOption(title: String, text: String, action: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            action()
        }
    }
}

/** The pairing of a new device: only its side of it, with what to do on the other one. */
@Composable
fun ConnectScreen(model: SyncModel, scanQr: (suspend () -> String?)?, hasWorkspaces: Boolean) {
    val status by model.status.collectAsState()
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = READABLE_WIDTH),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Sincronizar com outro aparelho",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        Text(
            "No aparelho que já tem os seus dados, abra Dispositivos, ligue a sincronização " +
                "e toque em \"Parear novo\".",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (status.enabled && status.address == null) {
            Notice(
                "Este aparelho não está em uma rede local. Conecte-o ao mesmo Wi-Fi (ou cabo) do outro aparelho.",
                MaterialTheme.colorScheme.error,
                Modifier.testTag("connect-offline"),
            )
        }
        model.message?.takeIf { model.failed }?.let {
            Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("connect-error"))
        }
        JoinCard(model, scanQr, null, hasWorkspaces)
    }
}
