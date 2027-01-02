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
import com.luk3rr.mind.core.contract.TimeMode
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

/** What the reader says of the time: the timer, and the seconds of today spent on the document open in it. */
data class ReadingTime(val timer: TimeState, val documentSeconds: Int)

/** The timer (or what is read with it) as it is now, read again every second; `null` while there is none. */
@Composable
internal fun <T : Any> watchTimer(key: Any, read: suspend () -> T?): T? {
    var timer: T? by remember(key) { mutableStateOf(null) }
    LaunchedEffect(key) {
        while (true) {
            timer = read()
            delay(REFRESH_MS)
        }
    }
    return timer
}

/**
 * The time of reading of today, in every document and in this one, side by side; in front of them, why it is not
 * growing when it is not. Where the line is short the parts go to further lines, none of them cut.
 */
@Composable
internal fun ReadingTimes(time: ReadingTime?, modifier: Modifier = Modifier) {
    if (time == null) return
    val timer = time.timer
    val today = timer.bySource.reading
    if (timer.status == TimeStatus.IDLE && today == 0) return
    val paused = timer.status == TimeStatus.PAUSED
    // The timer started by hand takes the time for itself: nothing of it is counted as reading.
    val manual = timer.status == TimeStatus.RUNNING && timer.mode == TimeMode.MANUAL
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val warning = LocalPalette.current.warning
    FlowRow(
        modifier.testTag("time-label"),
        horizontalArrangement = Arrangement.spacedBy(Space.m, Alignment.CenterHorizontally),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (paused) Text(pausedLabel(timer.pausedReason), Modifier.testTag("time-status"), color = warning)
        if (manual) Text("Cronômetro manual ligado", Modifier.testTag("time-status"), color = warning)
        Text("Leitura hoje ${formatClock(today)}", Modifier.testTag("time-today"), color = color, maxLines = 1)
        Text(
            "Neste documento ${formatClock(time.documentSeconds)}",
            Modifier.testTag("time-document"),
            color = color,
            maxLines = 1,
        )
    }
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
