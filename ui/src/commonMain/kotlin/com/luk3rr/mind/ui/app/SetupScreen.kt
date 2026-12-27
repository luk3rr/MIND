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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ErrorInfo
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

/** Whether generating still lacks the key or the consent; `false` until the settings are read. */
internal val ConfiguracoesModel.setupMissing: Boolean
    get() = view?.let { !it.keyConfigured || !it.consentGiven } == true

/** Whether a model call was refused for the lack of the key or the consent, which the setup gives. */
internal fun ErrorInfo.asksForSetup() = code == ErrorCode.PROVIDER_KEY_MISSING || code == ErrorCode.CONSENT_REQUIRED

/** Opens the setup of the provider from a screen that was refused for the lack of it. */
internal val LocalOpenSetup = staticCompositionLocalOf<() -> Unit> { {} }

/** Brings back the notice about the missing provider; `null` while it is not put off. */
internal val LocalShowSetupNotice = staticCompositionLocalOf<(() -> Unit)?> { null }

/** The way to the setup, beside the refusal of a model call. */
@Composable
internal fun SetupLink() {
    val open = LocalOpenSetup.current
    TextButton(open, Modifier.heightIn(min = TOUCH_TARGET).testTag("setup-fix")) { Text("Configurar") }
}

/**
 * Says that generating needs a key and the consent, while one of them is missing and the folder can be written. It can
 * be put off with [onLater].
 */
@Composable
internal fun SetupBanner(settings: ConfiguracoesModel, canWrite: Boolean, onSetup: () -> Unit, onLater: () -> Unit) {
    LaunchedEffect(settings) { if (settings.view == null) settings.load() }
    if (!canWrite || !settings.setupMissing) return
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
        TextButton(onLater, Modifier.heightIn(min = TOUCH_TARGET).testTag("setup-dismiss")) {
            Text("Configurar depois")
        }
    }
}

/** Says that the notice was put off, where the settings are, with the way to bring it back. */
@Composable
internal fun HiddenSetupNotice() {
    val show = LocalShowSetupNotice.current ?: return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "O aviso do provedor de IA está oculto até o app ser aberto de novo.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(show, Modifier.testTag("setup-show-notice")) { Text("Mostrar o aviso") }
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
