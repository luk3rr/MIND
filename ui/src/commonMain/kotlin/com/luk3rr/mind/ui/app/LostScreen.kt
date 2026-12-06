/*
 * Filename: LostScreen.kt
 * Created on: December 6, 2026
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.sync.HistoryKind
import com.luk3rr.mind.core.sync.LostList
import com.luk3rr.mind.core.sync.LostVersion
import com.luk3rr.mind.core.sync.Restoration
import com.luk3rr.mind.core.sync.RestoreRefusal
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val WHEN_WIDTH = 96.dp
private val DEVICE_WIDTH = 90.dp
private val KIND_WIDTH = 80.dp
private val NAME_WIDTH = 160.dp
private val CHANGED_WIDTH = 160.dp
private const val DEVICE_GROW = 1f
private const val NAME_GROW = 2f

/** What one kind of thing is called when it is listed. */
private fun kindText(kind: HistoryKind) = when (kind) {
    HistoryKind.TOPIC -> "Tópico"
    HistoryKind.FOLDER -> "Pasta"
    HistoryKind.MATERIAL -> "Material"
    HistoryKind.CARD -> "Card"
    HistoryKind.QUESTION -> "Questão"
    HistoryKind.TASK -> "Tarefa"
    HistoryKind.COLLECTION -> "Coleção"
    else -> "Outro"
}

/** What a column of a row is called when it says what changed. */
private val COLUMN_WORDS = mapOf(
    "name" to "nome",
    "title" to "título",
    "payload_json" to "texto",
    "description" to "descrição",
    "due_date" to "prazo",
    "rank" to "posição",
    "status" to "situação",
    "topic_id" to "tópico",
    "folder_id" to "pasta",
    "state" to "estado",
)

/** `Mudou: nome, texto`; what the version said that the current one does not. */
internal fun changedText(version: LostVersion): String = if (version.changed.isEmpty()) {
    "Igual ao que vale agora, exceto por quando foi escrita"
} else {
    "Diferia em: " + version.changed.joinToString { COLUMN_WORDS[it] ?: it }
}

/** What stands in the way of bringing a version back, in the words shown to the person. */
internal fun refusalText(version: LostVersion, refusal: Restoration.Refused?): String {
    val what = kindText(version.kind).lowercase()
    val reason = when (refusal?.why) {
        null -> "Não foi possível tentar agora."
        RestoreRefusal.GONE -> "Esta versão já não está na lista."
        RestoreRefusal.DELETED -> "Este $what foi apagado, e o que se apaga continua apagado."
        RestoreRefusal.PARENT -> "Aquilo a que ele pertence foi apagado ou não está aqui."
        RestoreRefusal.NAME_TAKEN -> "O nome \"${refusal.about ?: version.name}\" já é de outro item."
    }
    return "$reason Nada foi alterado."
}

/** The versions that lost to those of another device, the newest first, so that nothing is lost without a trace. */
@Composable
fun LostScreen(model: SyncModel, tzOffset: TzOffset) {
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(model::back, Modifier.heightIn(min = TOUCH_TARGET).testTag("lost-back")) {
                Text("← Dispositivos")
            }
            Text(
                "Versões substituídas",
                Modifier.padding(start = Space.s).testTag(SCREEN_TITLE_TAG),
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        Text(
            "Quando dois aparelhos mudam a mesma linha, vale a mais recente; a que perdeu fica aqui. " +
                "Só deste aparelho. Ficam as 100 mais recentes de cada tipo.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (val state = model.lost) {
            LostState.Loading -> Text("Lendo as versões…", Modifier.testTag("lost-loading"))

            LostState.Failed -> Empty(
                "Não foi possível ler as versões substituídas. A sincronização continua funcionando.",
                "Tentar de novo",
                "lost-retry",
            ) { scope.launch { model.openLost() } }

            is LostState.Read -> if (state.list.versions.isEmpty()) {
                Empty("Nenhuma versão foi substituída.", "Voltar", "lost-empty-back", model::back)
            } else {
                Versions(state.list, tzOffset) { version, refused ->
                    scope.launch { refused(model.restore(version)) }
                }
            }
        }
    }
}

@Composable
private fun Empty(text: String, action: String, tag: String, onAction: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text, Modifier.testTag("lost-empty"))
            OutlinedButton(onAction, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text(action) }
        }
    }
}

private fun columns(nowMs: Long, tzOffset: TzOffset) = listOf(
    TableColumn<LostVersion>("Quando", WHEN_WIDTH, primary = true) { Text(whenText(it.replacedAtMs, nowMs, tzOffset)) },
    TableColumn("Aparelho", DEVICE_WIDTH, DEVICE_GROW) { Text(it.deviceName) },
    TableColumn("O quê", KIND_WIDTH, primary = true) { Text(kindText(it.kind)) },
    TableColumn("Nome", NAME_WIDTH, NAME_GROW, primary = true) { Text(it.name) },
    TableColumn("Versão que perdeu", CHANGED_WIDTH, NAME_GROW) { Text(changedText(it)) },
)

@Composable
private fun Versions(list: LostList, tzOffset: TzOffset, onRestore: (LostVersion, (Restoration?) -> Unit) -> Unit) {
    var asking by remember { mutableStateOf<LostVersion?>(null) }
    var answer by remember { mutableStateOf<Pair<LostVersion, Restoration?>?>(null) }
    Card(Modifier.fillMaxWidth()) {
        DataTable(columns(list.nowMs, tzOffset), list.versions, {
            it.key
        }, rowTag = { "lost-${it.key}" }, detail = { Detail(it) { version -> asking = version } })
    }
    asking?.let { version ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text("Restaurar esta versão?") },
            text = {
                Text(
                    "A versão de ${version.deviceName} volta a valer neste aparelho. A que vale agora fica guardada " +
                        "aqui, e o outro aparelho recebe a mudança na próxima troca.",
                )
            },
            confirmButton = {
                Button(
                    {
                        asking = null
                        onRestore(version) { result -> if (result != Restoration.Done) answer = version to result }
                    },
                    Modifier.testTag("lost-restore-confirm"),
                ) { Text("Restaurar") }
            },
            dismissButton = { TextButton({ asking = null }) { Text("Cancelar") } },
        )
    }
    answer?.let { (version, result) ->
        AlertDialog(
            onDismissRequest = { answer = null },
            title = { Text("Não foi possível restaurar") },
            text = { Text(refusalText(version, result as? Restoration.Refused), Modifier.testTag("lost-refusal")) },
            confirmButton = { Button({ answer = null }, Modifier.testTag("lost-refusal-ok")) { Text("Entendi") } },
        )
    }
}

/** What the narrow window left out of the line: who wrote the version and how it differed. */
@Composable
private fun Detail(version: LostVersion, onRestore: (LostVersion) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Text("Escrita por ${version.deviceName}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(changedText(version))
        Text("Em ${version.place}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(
            { onRestore(version) },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("lost-restore-${version.key}"),
        ) { Text("Restaurar") }
    }
}
