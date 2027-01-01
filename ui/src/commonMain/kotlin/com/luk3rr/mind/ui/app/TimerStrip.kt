/*
 * Filename: TimerStrip.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TimeState
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val REFRESH_MS = 1_000L

/**
 * The running (or paused) stopwatch, in sight away from the screens that show it in full. [inBar] draws it for the
 * status bar, small and in the colors of the bar.
 */
@Composable
internal fun TimerStrip(
    core: CoreApi,
    workspaceId: Int,
    enabled: Boolean,
    inBar: Boolean = false,
    /** Without the state in words, which the button already tells, where the line is short. */
    compact: Boolean = false,
) {
    if (!enabled) return
    val scope = rememberCoroutineScope()
    val workspace = remember(workspaceId) { WorkspaceOnlyInput(workspaceId) }
    var timer: TimeState? by remember(workspaceId) { mutableStateOf(null) }
    suspend fun read() {
        timer = (core.time.state(workspace) as? Result.Ok)?.data
    }
    LaunchedEffect(workspaceId) {
        while (true) {
            read()
            delay(REFRESH_MS)
        }
    }
    val current = timer?.takeIf { it.status != TimeStatus.IDLE } ?: return
    val running = current.status == TimeStatus.RUNNING
    val act = { change: suspend () -> Unit ->
        scope.launch {
            change()
            read()
        }
        Unit
    }
    Row(
        Modifier.heightIn(min = if (inBar) BAR_HEIGHT else TOUCH_TARGET).testTag("timer-strip"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 8.dp),
    ) {
        val time = formatClock(current.activeSeconds)
        val words = if (running) "contando" else pausedLabel(current.pausedReason).replaceFirstChar { it.lowercase() }
        val clock = if (compact) time else "$time · $words"
        val toggle = if (running) "Pausar" else "Retomar"
        val flip = { act { if (running) core.time.pause(workspace) else core.time.resume(workspace) } }
        val stop = { act { core.time.stop(workspace) } }
        if (inBar) {
            BarText(clock)
            BarButton(toggle, "strip-toggle", flip)
            BarButton("Encerrar", "strip-stop", stop)
        } else {
            Text(clock, color = MaterialTheme.colorScheme.primary)
            TextButton(flip, Modifier.testTag("strip-toggle")) { Text(toggle) }
            TextButton(stop, Modifier.testTag("strip-stop")) { Text("Encerrar") }
        }
    }
}
