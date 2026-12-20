/*
 * Filename: McpSettings.kt
 * Created on: December 20, 2026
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.mcp.McpControl
import com.luk3rr.mind.core.mcp.McpLogEntry
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.textColumn
import kotlinx.coroutines.launch

/** The MCP server of this app, on the desktop; `null` where there is none (Android has no server). */
internal val LocalMcp = compositionLocalOf<McpControl?> { null }

private const val LOG_SHOWN = 20
private val TIME_WIDTH = 90.dp
private val TOOL_WIDTH = 180.dp
private val WORKSPACE_WIDTH = 100.dp
private val OUTCOME_WIDTH = 220.dp

/** The server that lets an AI client of the person use the app: on or off, its address and token, and its record. */
@Composable
internal fun McpCard(control: McpControl, tzOffset: (Long) -> Int) {
    val state = control.state.collectAsState().value
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth().testTag("mcp-card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Servidor MCP (para IAs)", style = MaterialTheme.typography.titleMedium)
            Text(
                "Deixa uma IA de sua confiança consultar e alterar os seus estudos por este app. Ela nunca apaga " +
                    "dados, sincroniza nem lê a chave do provedor. Só funciona com o app aberto.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SwitchRow(
                state.enabled,
                if (state.enabled) "Servidor ligado" else "Servidor desligado",
                "mcp-switch",
                control::setEnabled,
            )
            if (state.enabled && !state.running && state.problem == null) {
                Text(
                    "O servidor começa quando uma pasta de dados for aberta.",
                    Modifier.testTag("mcp-waiting"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.problem?.let { Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("mcp-problem")) }
            state.url?.let { url ->
                Text("Endereço (só neste computador)", color = MaterialTheme.colorScheme.onSurfaceVariant)
                SelectionContainer { Text(url, Modifier.testTag("mcp-url")) }
                Text(
                    "Token (enviado em Authorization: Bearer)",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SelectionContainer { Text(state.token, Modifier.testTag("mcp-token")) }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Action("Copiar endereço", "mcp-copy-url") { scope.launch { clipboard.setClipEntry(textClip(url)) } }
                    Action("Copiar token", "mcp-copy-token") {
                        scope.launch { clipboard.setClipEntry(textClip(state.token)) }
                    }
                    Action("Gerar outro token", "mcp-new-token") { control.newToken() }
                }
                SwitchRow(
                    state.readOnly,
                    "Somente leitura (as IAs não criam nem alteram nada)",
                    "mcp-readonly",
                    control::setReadOnly,
                )
            }
            if (state.enabled || state.log.isNotEmpty()) McpLog(state.log, control, tzOffset)
        }
    }
}

@Composable
private fun SwitchRow(on: Boolean, label: String, tag: String, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Switch(on, change, Modifier.testTag(tag))
        Text(label)
    }
}

@Composable
private fun Action(label: String, tag: String, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text(label) }
}

/** What the AI clients called lately, the newest first. It never holds the content of a call nor the token. */
@Composable
private fun McpLog(log: List<McpLogEntry>, control: McpControl, tzOffset: (Long) -> Int) {
    Text("Registro das chamadas", style = MaterialTheme.typography.titleSmall)
    if (log.isEmpty()) {
        Text(
            "Nenhuma chamada ainda.",
            Modifier.testTag("mcp-log-empty"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    DataTable(
        columns = listOf(
            textColumn<McpLogEntry>("Hora", TIME_WIDTH) { clockOf(it.timeMs, tzOffset) },
            textColumn("Ferramenta", TOOL_WIDTH, primary = true) { it.tool },
            textColumn("Workspace", WORKSPACE_WIDTH) { it.workspaceId?.toString() ?: "—" },
            textColumn("Resultado", OUTCOME_WIDTH, grow = 1f) { it.outcome },
        ),
        rows = log.take(LOG_SHOWN),
        rowKey = { it },
        modifier = Modifier.testTag("mcp-log"),
    )
    Action("Limpar registro", "mcp-log-clear") { control.clearLog() }
}
