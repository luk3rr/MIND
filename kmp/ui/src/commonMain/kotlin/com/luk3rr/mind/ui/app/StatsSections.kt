/*
 * Filename: StatsSections.kt
 * Created on: December 3, 2026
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.StatsSummary
import com.luk3rr.mind.core.contract.TimeStats
import com.luk3rr.mind.core.contract.TopicStat
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val PERCENT = 100

/** What was done today against the daily goal, which can be changed here, and the totals. */
@Composable
internal fun TodayCard(summary: StatsSummary, model: StatsModel, canWrite: Boolean) {
    var editing by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Hoje", style = MaterialTheme.typography.titleMedium)
            Text("${summary.activityToday} atividades", Modifier.testTag("stats-today"))
            Text("Meta de cards: ${summary.reviewedToday} de ${summary.goal}", Modifier.testTag("stats-goal"))
            Text(
                "No total: ${summary.totalReviews} revisões e ${summary.totalAttempts} respostas.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (canWrite) {
                TextButton({ editing = true }, Modifier.heightIn(min = TOUCH_TARGET).testTag("stats-goal-edit")) {
                    Text("Editar meta")
                }
            }
        }
    }
    if (editing) GoalDialog(summary.goal, model) { editing = false }
}

@Composable
private fun GoalDialog(goal: Int, model: StatsModel, onClose: () -> Unit) {
    var value by remember { mutableStateOf(goal.toString()) }
    var problem: String? by remember { mutableStateOf(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Editar meta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value,
                    { value = it },
                    Modifier.testTag("stats-goal-field"),
                    label = { Text("Cards por dia") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = model.saveGoal(value.trim().toIntOrNull())
                        if (problem == null) onClose()
                    }
                },
                Modifier.testTag("stats-goal-save"),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

/** The time studied over the last days: totals, a chart by day and the shares by topic and by material. */
@Composable
internal fun TimeSection(model: StatsModel) {
    val scope = rememberCoroutineScope()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Tempo de estudo", style = MaterialTheme.typography.titleLarge)
        TIME_PERIODS.forEach { days ->
            FilterChip(
                model.period == days,
                { scope.launch { model.showPeriod(days) } },
                { Text("$days dias") },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("period-$days"),
            )
        }
    }
    val time = model.time ?: return
    if (time.totalSeconds == 0) {
        Text("Ainda não há tempo registrado neste período.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    TimeTotals(time)
    TimeChart(time.byDay)
    Shares("Tempo por tópico", time.byTopic.map { (it.name ?: "Sem tópico") to it.seconds }, time.totalSeconds)
    if (time.byMaterial.isNotEmpty()) {
        Shares("Tempo por material", time.byMaterial.map { it.title to it.seconds }, time.totalSeconds)
    }
}

@Composable
private fun TimeTotals(time: TimeStats) {
    val best = time.bestDay?.let { " · melhor dia ${shortDay(it.day)} (${formatDuration(it.seconds)})" }.orEmpty()
    Text(
        "Total ${formatDuration(time.totalSeconds)} · média ${formatDuration(time.avgPerDaySeconds)} por dia$best",
        Modifier.testTag("time-totals"),
    )
}

@Composable
private fun Shares(title: String, rows: List<Pair<String, Int>>, total: Int) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            rows.forEach { (name, seconds) ->
                val share = (seconds.toDouble() / total * PERCENT).roundToInt()
                Text("$name · ${formatDuration(seconds)} · $share%")
            }
        }
    }
}

/** The topics with the lowest accuracy, each with a way to generate practice for it. */
@Composable
internal fun WeakTopicsCard(weakest: List<TopicStat>, canWrite: Boolean, onTrain: (Int) -> Unit) {
    val trainable = weakest.mapNotNull { topic ->
        topic.topicId?.let { id -> topic.name?.let { Triple(id, it, topic) } }
    }
    if (trainable.isEmpty()) return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tópicos para reforçar", style = MaterialTheme.typography.titleMedium)
            Text(
                "Os de menor acerto entre os que já têm respostas suficientes.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            trainable.forEach { (id, name, topic) ->
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("$name · ${percent(topic.accuracy)} de acerto em ${topic.events} eventos")
                    if (canWrite) {
                        OutlinedButton(
                            { onTrain(id) },
                            Modifier.heightIn(min = TOUCH_TARGET).testTag("weak-train-$id"),
                        ) { Text("Treinar") }
                    }
                }
            }
        }
    }
}
