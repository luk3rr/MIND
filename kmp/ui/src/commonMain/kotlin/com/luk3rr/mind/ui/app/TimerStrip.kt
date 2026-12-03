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
import androidx.compose.material3.TextButton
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TOUCH_TARGET = 48.dp
private const val REFRESH_MS = 1_000L

/** The running (or paused) stopwatch, in sight on every screen that does not already show it. */
@Composable
internal fun TimerStrip(core: CoreApi, workspaceId: Int, enabled: Boolean) {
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
    Row(
        Modifier.heightIn(min = TOUCH_TARGET).testTag("timer-strip"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "${formatClock(current.activeSeconds)} · ${if (running) "contando" else "pausado"}",
            color = MaterialTheme.colorScheme.primary,
        )
        TextButton(
            {
                scope.launch {
                    if (running) core.time.pause(workspace) else core.time.resume(workspace)
                    read()
                }
            },
            Modifier.testTag("strip-toggle"),
        ) { Text(if (running) "Pausar" else "Retomar") }
        TextButton(
            {
                scope.launch {
                    core.time.stop(workspace)
                    read()
                }
            },
            Modifier.testTag("strip-stop"),
        ) { Text("Encerrar") }
    }
}
