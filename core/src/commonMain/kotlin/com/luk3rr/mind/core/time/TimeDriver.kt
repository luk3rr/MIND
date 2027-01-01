/*
 * Filename: TimeDriver.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.time

import com.luk3rr.mind.core.TimeApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive

/** How often the timer looks for idleness and decides whether to save the open interval. */
const val TICK_MS: Long = 5_000

/**
 * The moments the app lost the focus: on the desktop, the window; on Android, the app going to the background. Each
 * platform provides one; the core only listens.
 */
interface AppFocus {
    val lost: Flow<Unit>
}

/**
 * Calls `tick` every [periodMs] until the coroutine is cancelled. The app runs it in its own scope while it is open,
 * so the timers keep saving without any screen asking.
 */
suspend fun TimeApi.runTicker(periodMs: Long = TICK_MS) {
    while (currentCoroutineContext().isActive) {
        delay(periodMs)
        tick()
    }
}

/** Calls `blur` every time the app loses the focus, until the coroutine is cancelled. */
suspend fun TimeApi.followFocus(focus: AppFocus) {
    focus.lost.collect { blur() }
}
