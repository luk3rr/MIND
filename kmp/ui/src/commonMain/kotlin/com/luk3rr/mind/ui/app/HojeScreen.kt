/*
 * Filename: HojeScreen.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

private const val SECONDS_PER_MINUTE = 60

/** The Today screen: what is due, what is new, what was done, the goals and a way to start studying. */
@Composable
fun HojeScreen(
    model: TodayModel,
    onStudy: () -> Unit,
    onPending: () -> Unit,
    sync: SyncModel? = null,
    tzOffset: (Long) -> Int = { 0 },
    onSync: () -> Unit = {},
    actions: TodayActions = TodayActions(),
    timer: @Composable () -> Unit = {},
) {
    LaunchedEffect(model) { model.load() }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Hoje", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag(SCREEN_TITLE_TAG))
        sync?.let { SyncNotice(it, tzOffset, onSync) }
        timer()
        when (val state = model.state) {
            TodayState.Loading -> Text("Carregando…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TodayState.Empty -> NothingYet(actions.openLibrary)
            is TodayState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is TodayState.Ready -> Ready(state.data, onStudy, onPending, actions)
        }
    }
}

/** Where the cards of Today lead besides studying and the pending feedback. */
class TodayActions(
    val openLibrary: () -> Unit = {},
    val practice: () -> Unit = {},
    val train: (Int) -> Unit = {},
    val canWrite: Boolean = true,
)

@Composable
private fun NothingYet(onLibrary: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Nenhum material ainda", style = MaterialTheme.typography.titleMedium)
            Text(
                "Importe um PDF, um documento ou uma página web para começar a gerar cards.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onLibrary, Modifier.testTag("today-library")) { Text("Ir para a Biblioteca") }
        }
    }
}

@Composable
private fun Ready(data: TodayData, onStudy: () -> Unit, onPending: () -> Unit, actions: TodayActions) {
    if (data.library.pendingFeedback > 0) PendingFeedback(data.library.pendingFeedback, onPending)
    Button(onClick = onStudy, modifier = Modifier.testTag("study-now")) { Text("Estudar agora") }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Figure("Vencidos", data.counts.review, Modifier.weight(1f))
        Figure("Aprendendo", data.counts.learning, Modifier.weight(1f))
        Figure("Novos", data.counts.newAvailable, Modifier.weight(1f))
        Figure("Feitos hoje", data.counts.reviewedToday, Modifier.weight(1f))
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val goal = data.settings.dailyGoal
            Text(
                "Meta diária: ${data.counts.reviewedToday} de $goal cards",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(progress = {
                (data.counts.reviewedToday.toFloat() / goal).coerceIn(0f, 1f)
            }, Modifier.fillMaxWidth())
            if (data.timeSeconds != null && data.goalMinutes != null) {
                val minutes = data.timeSeconds / SECONDS_PER_MINUTE
                Text(
                    "Tempo hoje: $minutes min de ${data.goalMinutes} min",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (data.goalMinutes > 0) {
                    LinearProgressIndicator(
                        progress = { (minutes.toFloat() / data.goalMinutes).coerceIn(0f, 1f) },
                        Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
    Card(Modifier.fillMaxWidth()) {
        val library = data.library
        Text(
            "Biblioteca: ${library.materials} materiais · ${library.cards} cards · ${library.questions} questões",
            Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    WeakTopicsCard(data.weakest, actions.canWrite, actions.train)
    if (data.toPractice > 0) ToPractice(data.toPractice, actions.practice)
}

@Composable
private fun PendingFeedback(count: Int, onPending: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Você tem $count respostas aguardando feedback.",
                Modifier.weight(1f).testTag("pending-banner"),
            )
            OutlinedButton(onClick = onPending, modifier = Modifier.testTag("pending-open")) {
                Text("Ver o feedback")
            }
        }
    }
}

@Composable
private fun ToPractice(count: Int, onPractice: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Questões para praticar: $count", Modifier.weight(1f))
            OutlinedButton(onPractice, Modifier.testTag("today-practice")) { Text("Praticar questões") }
        }
    }
}

@Composable
private fun Figure(label: String, value: Int, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value.toString(), style = MaterialTheme.typography.headlineLarge)
        }
    }
}

/** What synchronization did since the app opened, and the conflicts that wait for a choice. */
@Composable
private fun SyncNotice(sync: SyncModel, tzOffset: (Long) -> Int, onOpen: () -> Unit) {
    val status by sync.status.collectAsState()
    val last = status.lastExchange
    if (last != null) {
        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Sincronizado com ${last.deviceName} às ${clockOf(
                        last.atMs,
                        tzOffset,
                    )}: ${last.workspaces.joinToString()}.",
                    Modifier.weight(1f).testTag("sync-notice"),
                )
                OutlinedButton(onClick = onOpen, modifier = Modifier.testTag("sync-notice-open")) { Text("Ver") }
            }
        }
    }
    status.devices.firstOrNull { it.problem != null }?.let { device ->
        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "A sincronização com ${device.name} falhou: ${device.problem?.message}",
                    Modifier.weight(1f).testTag("sync-problem-notice"),
                    color = MaterialTheme.colorScheme.error,
                )
                OutlinedButton(onClick = onOpen, modifier = Modifier.testTag("sync-problem-open")) { Text("Ver") }
            }
        }
    }
    status.conflicts.firstOrNull()?.let {
        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Conflito em \"${it.workspaceName}\": escolha qual versão manter.",
                    Modifier.weight(1f).testTag("sync-conflict-notice"),
                    color = MaterialTheme.colorScheme.error,
                )
                OutlinedButton(onClick = onOpen, modifier = Modifier.testTag("sync-conflict-open")) { Text("Resolver") }
            }
        }
    }
}
