/*
 * Filename: SetupScreen.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

enum class SetupStep(val title: String) {
    PROVIDER("Passo 1 de 2: chave e modelos"),
    PRIVACY("Passo 2 de 2: privacidade"),
}

/** The first-run setup while it is open: the key and the models, then the consent to send excerpts. */
class SetupFlow {
    var step: SetupStep? by mutableStateOf(null)
        private set

    fun open() {
        step = SetupStep.PROVIDER
    }

    fun next() {
        step = SetupStep.PRIVACY
    }

    fun close() {
        step = null
    }
}

/** Says that generating needs a key and the consent, while one of them is missing and the folder can be written. */
@Composable
internal fun SetupBanner(settings: ConfiguracoesModel, canWrite: Boolean, onSetup: () -> Unit) {
    LaunchedEffect(settings) { if (settings.view == null) settings.load() }
    val view = settings.view ?: return
    if (!canWrite || (view.keyConfigured && view.consentGiven)) return
    FlowRow(
        Modifier.fillMaxWidth().testTag("setup-banner"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Configure o provedor de IA para gerar flashcards e questões.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onSetup, Modifier.heightIn(min = TOUCH_TARGET).testTag("setup-open")) { Text("Configurar") }
    }
}

/** The two steps of the setup; either can be left for later. */
@Composable
internal fun SetupScreen(settings: ConfiguracoesModel, flow: SetupFlow, onLeave: () -> Unit) {
    val step = flow.step ?: return
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Configurar o provedor de IA",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        Text(step.title, Modifier.testTag("setup-step"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        settings.error?.let { Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("setup-error")) }
        if (settings.view == null) return@Column
        when (step) {
            SetupStep.PROVIDER -> {
                ProviderFields(settings)
                SetupButtons("Continuar", onLeave) { scope.launch { if (settings.saveProvider()) flow.next() } }
            }

            SetupStep.PRIVACY -> {
                PrivacyCard()
                SetupButtons("Aceito", onLeave) {
                    scope.launch {
                        settings.setConsent(true)
                        if (settings.error == null) onLeave()
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderFields(settings: ConfiguracoesModel) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Provedor: OpenRouter", style = MaterialTheme.typography.titleMedium)
            Text(
                keyText(settings.view?.keySource),
                Modifier.testTag("key-status"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            KeyField(settings, enabled = true)
            ModelFields(settings, enabled = true)
        }
    }
}

@Composable
private fun PrivacyCard() {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("O que será enviado", style = MaterialTheme.typography.titleMedium)
            Text(
                "Para gerar e verificar itens, trechos do seu material são enviados ao provedor escolhido " +
                    "(OpenRouter) e ao modelo selecionado. O arquivo inteiro nunca é enviado de uma vez e nada é " +
                    "enviado a servidores do MIND, que não existem.",
            )
        }
    }
}

@Composable
private fun SetupButtons(confirm: String, onLater: () -> Unit, onConfirm: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onConfirm, Modifier.heightIn(min = TOUCH_TARGET).testTag("setup-confirm")) { Text(confirm) }
        TextButton(onLater, Modifier.heightIn(min = TOUCH_TARGET).testTag("setup-later")) {
            Text("Fazer isso depois")
        }
    }
}
