/*
 * Filename: StudyDone.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.clock.localClock
import com.luk3rr.mind.core.contract.StudyCounts
import com.luk3rr.mind.core.contract.Waiting
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TICK_MS = 15_000L
private const val ARRIVAL_SLACK_MS = 500L
private const val MS_PER_MINUTE = 60_000L

/**
 * The queue has nothing to show now: what was done, the cards that come back later today (which can be pulled forward)
 * and the new cards held back by the daily limit.
 */
@Composable
internal fun StudyDone(
    state: StudyState.Empty,
    model: StudyRunModel,
    tzOffset: (Long) -> Int,
    onBack: () -> Unit,
    onSettings: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val title =
                if (state.studied > 0) {
                    "Sessão concluída: ${state.studied} cards em ${state.minutes} min."
                } else {
                    "Nada para estudar agora."
                }
            Text(title, modifier = Modifier.testTag("empty-title"))
            state.waiting?.let { waiting ->
                WaitingCards(waiting, model, tzOffset) { scope.launch { model.change { studyEarly() } } }
            }
            model.counts?.takeIf { it.newWaiting > 0 }?.let { counts ->
                DailyLimit(counts, onMore = { scope.launch { model.change { moreNew() } } }, onSettings)
            }
            OutlinedButton(onClick = onBack) { Text("Voltar a Hoje") }
        }
    }
}

/** The cards that wait for their time: the countdown follows the clock and they come back by themselves. */
@Composable
private fun WaitingCards(waiting: Waiting, model: StudyRunModel, tzOffset: (Long) -> Int, onEarly: () -> Unit) {
    var left by remember(waiting.due) { mutableStateOf(model.millisUntil(waiting.due)) }
    LaunchedEffect(waiting.due) {
        while (left + ARRIVAL_SLACK_MS > 0) {
            delay(minOf(left + ARRIVAL_SLACK_MS, TICK_MS))
            left = model.millisUntil(waiting.due)
        }
        model.next()
    }
    val minutes = (left + MS_PER_MINUTE - 1).floorDiv(MS_PER_MINUTE)
    val remaining = if (minutes <= 0) "agora" else "em $minutes min"
    val at = localClock(waiting.due, tzOffset)
    val one = waiting.count == 1
    Text(
        if (one) {
            "Seu próximo card volta às $at ($remaining)."
        } else {
            "Seus próximos ${waiting.count} cards voltam a partir das $at ($remaining)."
        },
        Modifier.testTag("study-waiting"),
    )
    Button(onEarly, Modifier.testTag("study-early")) {
        Text(if (one) "Estudar esse card agora, sem esperar" else "Estudar esses ${waiting.count} cards agora")
    }
}

@Composable
private fun DailyLimit(counts: StudyCounts, onMore: () -> Unit, onSettings: () -> Unit) {
    val seen = if (counts.newStudiedToday == 1) "card novo" else "cards novos"
    val wait = if (counts.newWaiting == 1) "espera" else "esperam"
    Text("Limite diário de cards novos atingido", style = MaterialTheme.typography.titleMedium)
    Text(
        "Você já viu ${counts.newStudiedToday} $seen hoje e ${counts.newWaiting} $wait pelo próximo dia.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onMore, Modifier.testTag("more-new")) {
            Text("Estudar mais ${minOf(MORE_NEW, counts.newWaiting)} novos")
        }
        TextButton(onSettings, Modifier.testTag("change-limit")) { Text("Mudar o limite diário") }
    }
}
