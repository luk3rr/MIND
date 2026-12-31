/*
 * Filename: ConfiguracoesScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.CostLine
import com.luk3rr.mind.core.contract.KeySource
import com.luk3rr.mind.core.text.dollars
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val DATE_CHARS = 10

/** The settings of the model provider: the key, the models, the consent to send excerpts and what each month cost. */
@Composable
fun ConfiguracoesScreen(model: ConfiguracoesModel, canWrite: Boolean, tzOffset: (Long) -> Int = { 0 }) {
    LaunchedEffect(model) { if (model.view == null) model.load() }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Configurações",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("settings-error")) }
        model.notice?.let { Notice(it, MaterialTheme.colorScheme.primary, Modifier.testTag("settings-notice")) }
        if (canWrite && model.setupMissing) HiddenSetupNotice()
        if (model.view != null) {
            KeyCard(model, canWrite, scope)
            ModelsCard(model, canWrite, scope)
            ConsentCard(model, canWrite, scope)
            CostCard(model, scope)
        }
        AppearanceCard()
        LocalUpdates.current?.let { UpdateCard(it, canWrite) }
        LocalMcp.current?.let { McpCard(it, tzOffset) }
    }
}

internal fun keyText(source: KeySource?) = when (source) {
    KeySource.ENVIRONMENT -> "Chave configurada (variável de ambiente OPENROUTER_API_KEY)."
    KeySource.STORED -> "Chave configurada (guardada neste computador, cifrada)."
    null -> "Nenhuma chave configurada."
}

@Composable
private fun KeyCard(model: ConfiguracoesModel, canWrite: Boolean, scope: CoroutineScope) {
    val view = checkNotNull(model.view)
    var removing by remember { mutableStateOf(false) }
    if (removing) {
        RemoveKeyDialog({ removing = false }) {
            removing = false
            scope.launch { model.clearKey() }
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Provedor: OpenRouter", style = MaterialTheme.typography.titleMedium)
            Text(
                keyText(view.keySource),
                Modifier.testTag("key-status"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            KeyField(model, canWrite)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Button(
                    { scope.launch { model.saveKey() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("key-save"),
                    enabled = canWrite,
                ) { Text("Salvar chave") }
                DangerButton(
                    { removing = true },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("key-clear"),
                    enabled = canWrite && view.keySource == KeySource.STORED,
                ) { Text("Remover chave") }
                OutlinedButton(
                    { scope.launch { model.testConnection() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("key-test"),
                ) { Text("Testar conexão") }
            }
        }
    }
}

/** The key is erased from this device, and only the person has another copy of it. */
@Composable
private fun RemoveKeyDialog(onClose: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Remover a chave de API?") },
        text = {
            Text("A chave é apagada deste aparelho. Para usar o provedor de novo será preciso informá-la outra vez.")
        },
        confirmButton = {
            DangerButton(onConfirm, Modifier.testTag("key-clear-confirm"), confirm = true) { Text("Remover chave") }
        },
        dismissButton = { TextButton(onClose, Modifier.testTag("key-clear-cancel")) { Text("Cancelar") } },
    )
}

@Composable
private fun ModelsCard(model: ConfiguracoesModel, canWrite: Boolean, scope: CoroutineScope) {
    val view = checkNotNull(model.view)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Modelos e limite", style = MaterialTheme.typography.titleMedium)
            ModelFields(model, canWrite)
            Text(
                "${view.knownModels.size} modelos com preço conhecido.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("models-known"),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Button(
                    { scope.launch { model.saveModels() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("models-save"),
                    enabled = canWrite,
                ) { Text("Salvar") }
                OutlinedButton(
                    { scope.launch { model.refreshModels() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("models-refresh"),
                    enabled = canWrite,
                ) { Text("Atualizar lista de modelos") }
            }
        }
    }
}

@Composable
internal fun KeyField(model: ConfiguracoesModel, enabled: Boolean) {
    OutlinedTextField(
        model.apiKey,
        { model.apiKey = it },
        Modifier.fillMaxWidth().testTag("key-field"),
        label = { Text("Nova chave de API") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions.Default,
        enabled = enabled,
    )
}

/** The three models and the monthly limit. */
@Composable
internal fun ModelFields(model: ConfiguracoesModel, enabled: Boolean) {
    ModelField("Modelo de geração", model.generationModel, "model-generation", enabled) { model.generationModel = it }
    ModelField("Modelo de verificação", model.judgeModel, "model-judge", enabled) { model.judgeModel = it }
    ModelField("Modelo de análise", model.analysisModel, "model-analysis", enabled) { model.analysisModel = it }
    ModelField("Limite mensal (US$)", model.limit, "model-limit", enabled) { model.limit = it }
}

@Composable
private fun ModelField(label: String, value: String, tag: String, canWrite: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        onChange,
        Modifier.fillMaxWidth().testTag(tag),
        label = { Text(label) },
        singleLine = true,
        enabled = canWrite,
    )
}

@Composable
private fun ConsentCard(model: ConfiguracoesModel, canWrite: Boolean, scope: CoroutineScope) {
    val view = checkNotNull(model.view)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Consentimento", style = MaterialTheme.typography.titleMedium)
            Text(
                "Para gerar itens e analisar materiais, trechos dos seus materiais são enviados ao OpenRouter. " +
                    "Nada é enviado sem a sua autorização, e a chave e o consentimento nunca saem deste aparelho.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Switch(
                    view.consentGiven,
                    { scope.launch { model.setConsent(it) } },
                    Modifier.testTag("consent-switch"),
                    enabled = canWrite,
                )
                Text(
                    if (view.consentGiven) {
                        "Autorizado em ${view.consentAcceptedAt?.take(
                            DATE_CHARS,
                        )}"
                    } else {
                        "Não autorizado"
                    },
                    Modifier.testTag("consent-status"),
                )
            }
        }
    }
}

@Composable
private fun CostCard(model: ConfiguracoesModel, scope: CoroutineScope) {
    val view = checkNotNull(model.view)
    val cost = model.cost
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Custos", style = MaterialTheme.typography.titleMedium)
            Text(
                "Neste mês: ${dollars(view.spentThisMonth)} de ${dollars(view.monthlyLimitUsd)}",
                Modifier.testTag("cost-month-total"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    { scope.launch { model.previousMonth() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("cost-previous"),
                ) { Text("‹") }
                Text(monthLabel(model.month ?: view.month), Modifier.testTag("cost-month"))
                OutlinedButton(
                    { scope.launch { model.nextMonth() } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("cost-next"),
                ) { Text("›") }
            }
            if (cost != null) {
                Text("Total do mês: ${dollars(cost.total)}", Modifier.testTag("cost-total"))
                if (cost.lines.isEmpty()) {
                    Text("Nenhuma chamada paga neste mês.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Calls(model.callsPosition, cost.lines)
            }
        }
    }
}

/** The paid calls of the month, searched and in pages. */
@Composable
private fun Calls(position: ListPosition, lines: List<CostLine>) {
    ListSearch(position, lines.size, "Buscar nas chamadas", "calls-search")
    val slice = position.slice(lines) { "${it.at} ${it.model} ${it.purpose}" }
    if (slice.items.isNotEmpty()) CallsTable(slice.items)
    Pager(position, slice)
}
