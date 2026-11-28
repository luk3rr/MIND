/*
 * Filename: TempoScreen.kt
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.SecondsBySource
import com.luk3rr.mind.core.contract.SessionInfo
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStats
import com.luk3rr.mind.core.contract.TimeStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3600
private const val MS = 1000L
private const val REFRESH_MS = 5_000L

private fun minutes(seconds: Int): Int = seconds / SECONDS_PER_MINUTE

const val TIMER_TAG: String = "timer-clock"

/** `1:05:09` or `05:09`. */
fun formatClock(seconds: Int): String {
    val h = seconds / SECONDS_PER_HOUR
    val m = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val s = seconds % SECONDS_PER_MINUTE
    val mm = m.toString().padStart(2, '0')
    val ss = s.toString().padStart(2, '0')
    return if (h > 0) "$h:$mm:$ss" else "$mm:$ss"
}

fun sourceLabel(source: TimeSource): String = when (source) {
    TimeSource.CARDS -> "Cards"
    TimeSource.PRACTICE -> "Prática"
    TimeSource.READING -> "Leitura"
    TimeSource.MANUAL -> "Manual"
}

/** The Time screen: the study stopwatch, today's time, the latest intervals and the settings. */
@Composable
fun TempoScreen(model: TimeModel, nowMs: () -> Long, canWrite: Boolean) {
    var now by remember { mutableLongStateOf(nowMs()) }
    // The timer needs to write; in a read-only folder the screen only explains why it is off.
    LaunchedEffect(model, canWrite) { if (canWrite) model.load() }
    // The clock moves every second without asking the core; the core is asked again every few seconds.
    LaunchedEffect(model) {
        var sinceRead = 0L
        while (true) {
            delay(MS)
            now = nowMs()
            sinceRead += MS
            if (sinceRead >= REFRESH_MS && canWrite) {
                sinceRead = 0
                model.load()
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Tempo", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag(SCREEN_TITLE_TAG))
        if (!canWrite) {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    "O tempo de estudo só funciona numa pasta de cópia. Use o botão acima para marcar esta pasta.",
                    Modifier.padding(24.dp).testTag("time-read-only"),
                )
            }
            return@Column
        }
        when (val state = model.state) {
            TimeScreenState.Loading -> Text("Carregando…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            is TimeScreenState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is TimeScreenState.Ready -> TimeReady(model, state.data, now, canWrite)
        }
    }
}

@Composable
private fun TimeReady(model: TimeModel, data: TimeData, now: Long, canWrite: Boolean) {
    var editing by remember { mutableStateOf(false) }
    var deleting: SessionInfo? by remember { mutableStateOf(null) }
    val running = data.state.status == TimeStatus.RUNNING
    val extra = if (running) ((now - data.fetchedAt) / MS).toInt().coerceAtLeast(0) else 0
    model.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Stopwatch(model, data.state, extra, canWrite)
    GoalCard(data, extra) { editing = true }
    BySource(data.state.bySource)
    Intervals(data.sessions, canWrite) { deleting = it }
    WeekCard(data.week)
    if (editing) {
        SettingsDialog(data, canWrite, onSave = model::saveSettings, onClose = { editing = false })
    }
    deleting?.let { DeleteDialog(it, model) { deleting = null } }
}

@Composable
private fun Stopwatch(model: TimeModel, state: TimeState, extra: Int, canWrite: Boolean) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                when (state.status) {
                    TimeStatus.IDLE -> "Parado"
                    TimeStatus.RUNNING -> "Estudando"
                    TimeStatus.PAUSED -> "Pausado"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatClock(state.activeSeconds + extra),
                style = MaterialTheme.typography.displayMedium,
                modifier = Modifier.testTag(TIMER_TAG),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                when (state.status) {
                    TimeStatus.IDLE ->
                        TimerButton("Iniciar", "timer-start", canWrite) { scope.launch { model.start(null) } }

                    TimeStatus.RUNNING ->
                        TimerButton("Pausar", "timer-pause", canWrite, outlined = true) {
                            scope.launch { model.pause() }
                        }

                    TimeStatus.PAUSED ->
                        TimerButton("Retomar", "timer-resume", canWrite) { scope.launch { model.resume() } }
                }
                if (state.status != TimeStatus.IDLE) {
                    TimerButton("Encerrar", "timer-stop", canWrite, outlined = true) { scope.launch { model.stop() } }
                }
            }
            if (!canWrite) {
                Text(
                    "Somente leitura: escolha uma pasta de cópia para gravar o tempo.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BySource(by: SecondsBySource) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Hoje por fonte", style = MaterialTheme.typography.titleMedium)
            listOf(
                TimeSource.CARDS to by.cards,
                TimeSource.PRACTICE to by.practice,
                TimeSource.READING to by.reading,
                TimeSource.MANUAL to by.manual,
            ).forEach { (source, seconds) -> Text("${sourceLabel(source)}: ${minutes(seconds)} min") }
        }
    }
}

@Composable
private fun Intervals(sessions: List<SessionInfo>, canWrite: Boolean, onDelete: (SessionInfo) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Últimos intervalos", style = MaterialTheme.typography.titleMedium)
            if (sessions.isEmpty()) {
                Text("Nenhum intervalo registrado ainda.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            sessions.forEach { session ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${session.day} · ${sourceLabel(session.source)} · ${formatClock(session.seconds)}" +
                            (session.topicName?.let { " · $it" } ?: ""),
                        Modifier.weight(1f),
                    )
                    if (canWrite) TextButton({ onDelete(session) }) { Text("Excluir") }
                }
            }
        }
    }
}

@Composable
private fun WeekCard(week: TimeStats) {
    Card(Modifier.fillMaxWidth()) {
        Text(
            "Últimos 7 dias: ${minutes(week.totalSeconds)} min · média ${minutes(week.avgPerDaySeconds)} min/dia" +
                (week.bestDay?.let { " · melhor dia ${it.day} (${minutes(it.seconds)} min)" } ?: ""),
            Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun GoalCard(data: TimeData, extra: Int, onEdit: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val minutes = minutes(data.state.todaySeconds + extra)
            val goal = data.state.goalMinutes
            Text(
                if (goal > 0) "Meta de hoje: $minutes de $goal min" else "Hoje: $minutes min (sem meta)",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (goal > 0) {
                LinearProgressIndicator({ (minutes.toFloat() / goal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
            }
            TextButton(onEdit, modifier = Modifier.testTag("time-settings-open")) { Text("Ajustes do tempo") }
        }
    }
}

@Composable
private fun TimerButton(label: String, tag: String, enabled: Boolean, outlined: Boolean = false, onClick: () -> Unit) {
    val modifier = Modifier.testTag(tag)
    if (outlined) {
        OutlinedButton(onClick, modifier, enabled) { Text(label) }
    } else {
        Button(onClick, modifier, enabled) { Text(label) }
    }
}
