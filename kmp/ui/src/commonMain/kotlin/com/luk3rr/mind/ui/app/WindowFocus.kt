/*
 * Filename: WindowFocus.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalWindowInfo
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.time.AppFocus
import com.luk3rr.mind.core.time.followFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest

/** How long the app may be with no window focused before it counts as left. */
private const val FOCUS_MOVE_MS = 250L

/**
 * The moments the window of the app lost the focus: on the desktop the window was left, on Android the app went to the
 * background or something covered it. [isFocused] is read from Compose state, so a change is noticed at once.
 */
fun windowFocus(isFocused: () -> Boolean): AppFocus = object : AppFocus {
    override val lost: Flow<Unit> = snapshotFlow(isFocused).distinctUntilChanged()
        // The focus passing from one window of the app to another is not leaving the app.
        .transformLatest {
            if (!it) delay(FOCUS_MOVE_MS)
            emit(it)
        }
        .distinctUntilChanged().filter { !it }.map { }
}

/**
 * While this is in the composition and the app may write, losing the focus pauses the automatic counting. The app
 * keeps the focus while another of its windows has it, which [elsewhere] tells.
 */
@Composable
fun PauseTimerWhenFocusIsLost(core: CoreApi, workspaceId: Int, enabled: Boolean, elsewhere: () -> Boolean = { false }) {
    val window = LocalWindowInfo.current
    LaunchedEffect(window, workspaceId, enabled) {
        if (enabled) core.time.followFocus(workspaceId, windowFocus { window.isWindowFocused || elsewhere() })
    }
}
