/*
 * Filename: MainWindowState.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.rememberWindowState
import com.luk3rr.mind.ui.app.DesktopMemory
import com.luk3rr.mind.ui.app.SavedWindow
import com.luk3rr.mind.ui.app.defaultWindowSize
import com.luk3rr.mind.ui.app.placeWindow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import kotlin.math.roundToInt

private const val SETTLE_MS = 500L

/** The place of the window now; while it is not floating, the last floating place is kept. */
private fun WindowState.saved(before: SavedWindow): SavedWindow {
    // The full screen of the focus mode is of the moment, not how the person left the window.
    if (placement == WindowPlacement.Fullscreen) return before
    val at = position
    val bounds = if (placement == WindowPlacement.Floating && at is WindowPosition.Absolute) {
        Rectangle(
            at.x.value.roundToInt(),
            at.y.value.roundToInt(),
            size.width.value.roundToInt(),
            size.height.value.roundToInt(),
        )
    } else {
        before.bounds
    }
    return SavedWindow(bounds, placement == WindowPlacement.Maximized)
}

/** Puts the window in full screen and takes it back to how it was before. */
@Composable
internal fun rememberFullscreen(state: WindowState): (Boolean) -> Unit = remember(state) {
    var before = state.placement
    { on: Boolean ->
        if (on) {
            before = state.placement
            state.placement = WindowPlacement.Fullscreen
        } else {
            state.placement = before
        }
    }
}

/** The state of the main window, opened as it was left and remembered as the person changes it. */
@Composable
internal fun rememberMainWindowState(memory: DesktopMemory): WindowState {
    val last = remember { memory.window() }
    val screens = remember {
        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }
    }
    val place = remember { placeWindow(last.bounds, screens) }
    val (width, height) = defaultWindowSize()
    val state = rememberWindowState(
        placement = if (last.maximized) WindowPlacement.Maximized else WindowPlacement.Floating,
        position = place?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition.PlatformDefault,
        width = (place?.width ?: width).dp,
        height = (place?.height ?: height).dp,
    )
    LaunchedEffect(state) {
        var kept = last
        snapshotFlow { Triple(state.placement, state.position, state.size) }.collectLatest {
            delay(SETTLE_MS)
            kept = state.saved(kept)
            memory.saveWindow(kept)
        }
    }
    return state
}
