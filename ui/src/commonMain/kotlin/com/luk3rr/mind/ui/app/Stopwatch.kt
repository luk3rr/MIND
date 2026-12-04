/*
 * Filename: Stopwatch.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import kotlinx.coroutines.launch

/** The stopwatch on its own, for the Today screen; nothing is shown while the timer cannot be written. */
@Composable
internal fun TimerCard(model: TimeModel, nowMs: () -> Long, canWrite: Boolean) {
    if (!canWrite) return
    val now = tickingNow(model, nowMs, canWrite)
    val data = (model.state as? TimeScreenState.Ready)?.data ?: return
    model.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Stopwatch(model, data, data.since(now), canWrite)
}

@Composable
internal fun Stopwatch(model: TimeModel, data: TimeData, extra: Int, canWrite: Boolean) {
    val state: TimeState = data.state
    val scope = rememberCoroutineScope()
    var topic: Facet? by remember { mutableStateOf(null) }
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
                    TimeStatus.IDLE -> {
                        TimerButton("Iniciar", "timer-start", canWrite) {
                            scope.launch { model.start(topic?.number()) }
                        }
                        TopicChooser(data.topics, topic) { topic = it }
                    }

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
                    "Somente leitura: libere a gravação nesta pasta para marcar o tempo.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The topic the time is marked under; shown only when the workspace has topics. */
@Composable
private fun TopicChooser(topics: List<Facet>, chosen: Facet?, onChoose: (Facet?) -> Unit) {
    val named = topics.filter { it.number() != null }
    if (named.isEmpty()) return
    Chooser(
        "timer-topic",
        "Tópico",
        chosen?.label ?: "nenhum",
        listOf(Choice("Sem tópico") { onChoose(null) }) + named.map { Choice(it.label) { onChoose(it) } },
    )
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
