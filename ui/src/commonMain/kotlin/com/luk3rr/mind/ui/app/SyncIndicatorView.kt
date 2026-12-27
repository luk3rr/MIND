/*
 * Filename: SyncIndicatorView.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.sync.DeviceView
import com.luk3rr.mind.core.sync.FilesStatus
import com.luk3rr.mind.core.sync.LiveState
import com.luk3rr.mind.core.sync.SyncHistory
import com.luk3rr.mind.core.sync.SyncStatus
import com.luk3rr.mind.ui.controls.BarPanelButton
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DONE_MS = 3_000L
private const val TURN_MS = 1_600
private const val FULL_TURN = 360f
private const val UPDATES_SHOWN = 3

const val SYNC_INDICATOR_TAG: String = "bar-sync"

private const val ARROWS = "M20 11a8 8 0 0 0-14-4L4 9 M4 4v5h5 M4 13a8 8 0 0 0 14 4l2-2 M20 20v-5h-5"
private const val CLOUD = "M7 18h10a4 4 0 0 0 0-8a6 6 0 0 0-11-1a4.5 4.5 0 0 0 1 9"

private val syncIcons: Map<SyncIndicator, ImageVector> by lazy {
    val off = lines("$ARROWS M3 3l18 18")
    mapOf(
        SyncIndicator.OFF to off,
        SyncIndicator.NOT_PAIRED to off,
        SyncIndicator.SEARCHING to lines("M17 11a6 6 0 1 0-12 0a6 6 0 1 0 12 0 M16 16l5 5"),
        SyncIndicator.UP_TO_DATE to lines("$CLOUD M9 13l2 2l4-4"),
        SyncIndicator.SYNCING to lines(ARROWS),
        SyncIndicator.DONE to lines("M4 12l5 5L20 6"),
        SyncIndicator.ATTENTION to lines("M12 3L22 20H2Z M12 9v5 M12 17v.5"),
        SyncIndicator.PAUSED to lines("M9 5v14 M15 5v14"),
    )
}

/**
 * The icon of synchronization in the status bar and the small panel it opens. It only follows the flows of the state:
 * nothing is asked for on a timer, and it moves only while data does.
 */
@Composable
internal fun SyncIndicatorButton(bar: SyncBar) {
    val status by bar.model.status.collectAsState()
    val files by bar.model.api.files.collectAsState()
    val state = syncIndicator(status, files, justSynced(status))
    // Held here so what a button started goes on after the panel closes.
    val scope = rememberCoroutineScope()
    BarPanelButton(
        "Sincronização: ${state.label}",
        SYNC_INDICATOR_TAG,
        BAR_HEIGHT,
        { SyncIcon(state, Modifier.testTag("sync-icon-${state.name}")) },
    ) { close -> Panel(bar, status, files, state, scope, close) }
}

/** Whether an exchange that worked ended a moment ago, on this device or on the one that fetched from it. */
@Composable
private fun justSynced(status: SyncStatus): Boolean {
    val latest = status.devices.maxOfOrNull { it.lastSyncAtMs ?: 0L } ?: 0L
    var seen by remember { mutableStateOf(latest) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(latest) {
        val fresh = latest > seen
        seen = latest
        done = fresh
        if (fresh) {
            delay(DONE_MS)
            done = false
        }
    }
    return done
}

@Composable
private fun SyncIcon(state: SyncIndicator, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val ink: Color = when (state) {
        SyncIndicator.SYNCING -> palette.info
        SyncIndicator.DONE -> palette.success
        SyncIndicator.PAUSED -> palette.warning
        SyncIndicator.ATTENTION -> MaterialTheme.colorScheme.error
        else -> palette.muted
    }
    val turning = if (state == SyncIndicator.SYNCING) turning() else Modifier
    Icon(syncIcons.getValue(state), contentDescription = null, modifier.size(BAR_ICON).then(turning), tint = ink)
}

@Composable
private fun turning(): Modifier {
    val angle by rememberInfiniteTransition().animateFloat(
        0f,
        FULL_TURN,
        infiniteRepeatable(tween(TURN_MS, easing = LinearEasing)),
    )
    // Read while drawing, so turning does not compose anything again.
    return Modifier.graphicsLayer { rotationZ = angle }
}

@Composable
private fun Panel(
    bar: SyncBar,
    status: SyncStatus,
    files: FilesStatus,
    state: SyncIndicator,
    scope: CoroutineScope,
    close: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        SyncIcon(state)
        Text(state.title, Modifier.testTag("sync-panel-title"), style = MaterialTheme.typography.titleMedium)
    }
    when (state) {
        SyncIndicator.OFF -> Muted("Este aparelho não abre nenhuma porta de rede.")

        SyncIndicator.NOT_PAIRED -> Muted("Pareie outro aparelho para trocar dados.")

        else -> {
            Devices(status.devices, bar.tzOffset)
            if (status.live == LiveState.PAUSED) Muted("Nada é trocado sozinho.")
            Files(files)
            Updates(bar, status)
        }
    }
    bar.model.message?.takeIf { bar.model.failed }?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    HorizontalDivider()
    Actions(bar, status, state, scope, close)
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        Modifier.padding(top = Space.s),
        style = MaterialTheme.typography.labelMedium,
        color = LocalPalette.current.muted,
    )
}

@Composable
private fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.muted)
}

@Composable
private fun Devices(devices: List<DeviceView>, tzOffset: TzOffset) {
    Heading("Aparelhos")
    devices.forEach { device ->
        val last = device.lastSyncAtMs?.let { "última troca ${clockOf(it, tzOffset)}" } ?: "ainda sem troca"
        Text(
            (if (device.online) "● " else "○ ") + device.name,
            style = MaterialTheme.typography.bodyMedium,
        )
        Muted((if (device.online) "online" else "offline") + " · $last", Modifier.testTag("sync-panel-device"))
        device.problem?.let {
            Text(it.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun Files(files: FilesStatus) {
    val pending = fileLines(files)
    if (pending.isEmpty()) return
    Heading("Arquivos")
    pending.forEach { Muted(it, Modifier.testTag("sync-panel-file")) }
}

/** The last exchanges of the history, read again while the panel is open whenever the state changes. */
@Composable
private fun Updates(bar: SyncBar, status: SyncStatus) {
    var history: SyncHistory? by remember { mutableStateOf(null) }
    LaunchedEffect(status) {
        history = try {
            bar.model.api.history()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            null
        }
    }
    val read = history ?: return
    Heading("Últimas atualizações")
    if (read.entries.isEmpty()) Muted("Nada trocado ainda.")
    read.entries.take(UPDATES_SHOWN).forEach {
        Text(
            updateLine(it, withDevice = status.devices.size > 1),
            Modifier.testTag("sync-panel-update"),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Muted(whenText(it, read.nowMs, bar.tzOffset))
    }
}

@Composable
private fun Actions(bar: SyncBar, status: SyncStatus, state: SyncIndicator, scope: CoroutineScope, close: () -> Unit) {
    val model = bar.model
    val height = Modifier.heightIn(min = TOUCH_TARGET)
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        when (state) {
            SyncIndicator.OFF -> Button(
                { scope.launch { model.setEnabled(true) } },
                height.testTag("sync-panel-enable"),
            ) { Text("Ligar a sincronização") }

            SyncIndicator.NOT_PAIRED -> Button(
                {
                    close()
                    bar.openSettings()
                    scope.launch { model.showPairing() }
                },
                height.testTag("sync-panel-pair"),
            ) { Text("Parear aparelho") }

            else -> {
                OutlinedButton(
                    { scope.launch { model.syncNow(null) } },
                    height.testTag("sync-panel-now"),
                    enabled = !model.busy,
                ) { Text("Sincronizar agora") }
                val paused = status.live == LiveState.PAUSED
                OutlinedButton(
                    { scope.launch { model.setPaused(!paused) } },
                    height.testTag("sync-panel-pause"),
                ) { Text(if (paused) "Retomar" else "Pausar") }
            }
        }
        TextButton(
            {
                close()
                bar.openSettings()
            },
            height.testTag("sync-panel-settings"),
        ) { Text("Configurações ›") }
    }
}
