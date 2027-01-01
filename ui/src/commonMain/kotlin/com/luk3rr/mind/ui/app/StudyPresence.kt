/*
 * Filename: StudyPresence.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** How often, at most, the signs of the person are told to the timer. */
private val TELL_EVERY = 5.seconds

/** A scope that outlives the screens, for what has to be done as one goes away. */
val LocalLongScope = staticCompositionLocalOf<CoroutineScope?> { null }

/** When the timer was last told, so that a stream of events becomes one call now and then. */
private class Told {
    var at: TimeMark? = null

    fun due(): Boolean {
        if (at?.let { it.elapsedNow() < TELL_EVERY } == true) return false
        at = TimeSource.Monotonic.markNow()
        return true
    }
}

/**
 * Makes a study screen count: anything the person does on it (pointer, wheel, pen, keys) and coming back to its window
 * call [touched]; the screen going away calls [left]. The events are only watched, never taken from who wants them.
 */
@Composable
internal fun Modifier.studyPresence(key: Any, touched: suspend () -> Unit, left: suspend () -> Unit): Modifier {
    val touch by rememberUpdatedState(touched)
    val leave by rememberUpdatedState(left)
    val scope = rememberCoroutineScope()
    val outliving = LocalLongScope.current ?: scope
    val inUse = appInUse()
    val told = remember(key) { Told() }
    // The pointer passing over a window that is not in use is not the person studying in it.
    val sign = { if (inUse() && told.due()) scope.launch { touch() } }
    LaunchedEffect(inUse, key) {
        snapshotFlow(inUse).distinctUntilChanged().drop(1).filter { it }.collect { touch() }
    }
    DisposableEffect(key) { onDispose { outliving.launch { leave() } } }
    return pointerInput(key) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial)
                sign()
            }
        }
    }.onPreviewKeyEvent {
        sign()
        false
    }
}
