/*
 * Filename: HistoryScreen.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.sync.Effect
import com.luk3rr.mind.core.sync.HistoryEntry
import com.luk3rr.mind.core.sync.HistoryResult
import com.luk3rr.mind.core.sync.KindSummary
import com.luk3rr.mind.core.sync.SyncHistory
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val WHEN_WIDTH = 96.dp
private val PEER_WIDTH = 90.dp
private val WHAT_WIDTH = 90.dp
private val DIRECTION_WIDTH = 90.dp
private val ITEMS_WIDTH = 150.dp
private val RESULT_WIDTH = 112.dp
private val EFFECT_WIDTH = 76.dp
private const val PEER_GROW = 1f
private const val ITEMS_GROW = 3f

/** What the exchanges of this device did, the newest first; a line opens with the names of what travelled. */
@Composable
fun HistoryScreen(model: SyncModel, tzOffset: TzOffset) {
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(model::back, Modifier.heightIn(min = TOUCH_TARGET).testTag("history-back")) { Text("← Voltar") }
            Text(
                "Histórico da sincronização",
                Modifier.padding(start = Space.s).testTag(SCREEN_TITLE_TAG),
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        Text(
            "Só deste aparelho. Ficam as 200 trocas mais recentes com mudanças ou falha.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (val state = model.history) {
            HistoryState.Loading -> Text("Lendo o histórico…", Modifier.testTag("history-loading"))

            HistoryState.Failed -> Empty(
                "Não foi possível ler o histórico. A sincronização continua funcionando.",
                "Tentar de novo",
                "history-retry",
            ) { scope.launch { model.openHistory() } }

            is HistoryState.Read -> if (state.history.entries.isEmpty()) {
                Empty("Nenhuma troca com mudanças ainda.", "Voltar", "history-empty-back", model::back)
            } else {
                Entries(state.history, tzOffset)
            }
        }
    }
}

@Composable
private fun Empty(text: String, action: String, tag: String, onAction: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text, Modifier.testTag("history-empty"))
            OutlinedButton(onAction, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text(action) }
        }
    }
}

private fun columns(nowMs: Long, tzOffset: TzOffset) = listOf(
    TableColumn<HistoryEntry>("Quando", WHEN_WIDTH, primary = true) { Text(whenText(it.atMs, nowMs, tzOffset)) },
    TableColumn("Aparelho", PEER_WIDTH, PEER_GROW) { Text(it.deviceName) },
    TableColumn("O quê", WHAT_WIDTH, PEER_GROW, primary = true) { Text(it.what ?: "—") },
    TableColumn("Direção", DIRECTION_WIDTH) { Text(directionText(it.direction)) },
    TableColumn("Itens", ITEMS_WIDTH, ITEMS_GROW) { Text(itemsText(it)) },
    TableColumn("Resultado", RESULT_WIDTH, primary = true) { Result(it.result) },
)

@Composable
private fun Result(result: HistoryResult) {
    val palette = LocalPalette.current
    when (result) {
        HistoryResult.DONE -> Pill("Concluída", palette.success)
        HistoryResult.UNCONFIRMED -> Pill("Sem confirmação", palette.warning)
        HistoryResult.FAILED -> Pill("Falhou", MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun Entries(history: SyncHistory, tzOffset: TzOffset) {
    Card(Modifier.fillMaxWidth()) {
        DataTable(
            columns(history.nowMs, tzOffset),
            history.entries,
            { it.id },
            rowTag = { "history-${it.id}" },
            detail = { Detail(it) },
        )
    }
}

@Composable
private fun Detail(entry: HistoryEntry) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        if (entry.result == HistoryResult.FAILED) {
            Notice(failureDetail(entry), MaterialTheme.colorScheme.error, Modifier.testTag("history-failure"))
        }
        if (entry.result == HistoryResult.UNCONFIRMED) {
            Text("O outro aparelho ainda não disse se aplicou.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        entry.items.kinds.forEach { Group(it) }
        if (entry.items.replaced > 0) {
            Text(
                replacedText(entry.items.replaced),
                style = MaterialTheme.typography.bodySmall,
                color = LocalPalette.current.warning,
            )
        }
    }
}

private fun replacedText(count: Int) = if (count == 1) {
    "1 versão que perdeu para uma mais recente fica guardada neste aparelho."
} else {
    "$count versões que perderam para uma mais recente ficam guardadas neste aparelho."
}

@Composable
private fun Group(kind: KindSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(groupTitle(kind), style = MaterialTheme.typography.titleSmall)
        if (kind.names.isEmpty()) {
            Text(groupLine(kind))
        } else {
            kind.names.forEach { named ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    Column(Modifier.widthIn(min = EFFECT_WIDTH)) {
                        Pill(effectText(named.effect), colorOf(named.effect))
                    }
                    Text(named.name, Modifier.weight(1f))
                }
            }
            val more = kind.count - kind.names.size
            if (more > 0) Text("e mais $more", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun colorOf(effect: Effect?) = when (effect) {
    Effect.CREATED -> LocalPalette.current.success
    Effect.DELETED -> MaterialTheme.colorScheme.error
    Effect.CHANGED, null -> LocalPalette.current.info
}
