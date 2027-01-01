/*
 * Filename: StudyTimeViews.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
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
import com.luk3rr.mind.core.contract.PausedReason
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val REFRESH_MS = 1_000L
private const val SECONDS_PER_MINUTE = 60

/** Why the timer is not counting, in words. */
internal fun pausedLabel(reason: PausedReason?): String = when (reason) {
    PausedReason.IDLE -> "Pausado: sem atividade"
    PausedReason.BLUR -> "Pausado: janela sem foco"
    PausedReason.LEFT -> "Pausado: você saiu da tela"
    PausedReason.MANUAL, null -> "Pausado"
}

/** The timer as it is now, read again every second; `null` while there is none to show. */
@Composable
internal fun watchTimer(key: Any, read: suspend () -> TimeState?): TimeState? {
    var timer: TimeState? by remember(key) { mutableStateOf(null) }
    LaunchedEffect(key) {
        while (true) {
            timer = read()
            delay(REFRESH_MS)
        }
    }
    return timer
}

/** What a screen says of the time being counted on it: the stopwatch, or why it stopped. */
@Composable
internal fun TimeLabel(timer: TimeState?, modifier: Modifier = Modifier) {
    if (timer == null || timer.status == TimeStatus.IDLE) return
    val running = timer.status == TimeStatus.RUNNING
    Text(
        if (running) "Tempo ${formatClock(timer.activeSeconds)}" else pausedLabel(timer.pausedReason),
        modifier.testTag("time-label"),
        color = if (running) MaterialTheme.colorScheme.onSurfaceVariant else LocalPalette.current.warning,
        maxLines = 1,
    )
}

/**
 * The offer to count what went by after the idle limit: the person was reading without touching anything, or was away,
 * and only they know which.
 */
@Composable
internal fun MissedTimeOffer(timer: TimeState?, answer: suspend (count: Boolean) -> Unit) {
    val seconds = timer?.missedSeconds ?: return
    val scope = rememberCoroutineScope()
    val minutes = ((seconds + SECONDS_PER_MINUTE / 2) / SECONDS_PER_MINUTE).coerceAtLeast(1)
    FlowRow(
        Modifier.fillMaxWidth().testTag("missed-time"),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "A contagem pausou por falta de atividade. Você continuou estudando?",
            color = LocalPalette.current.warning,
        )
        Button({ scope.launch { answer(true) } }, Modifier.testTag("missed-time-count")) {
            Text("Somar $minutes min")
        }
        TextButton({ scope.launch { answer(false) } }, Modifier.testTag("missed-time-drop")) { Text("Não somar") }
    }
}
