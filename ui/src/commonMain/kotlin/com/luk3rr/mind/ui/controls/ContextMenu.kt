/*
 * Filename: ContextMenu.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("MatchingDeclarationName") // the area and the clicks name the file; the host is internal to them

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.round

/**
 * The context menu of one thing: the actions its [ActionMenu] offers, under [title] when the button that opens them
 * says something else than "Mais", and where the person asked for them.
 */
internal class ContextMenuHost {
    var actions by mutableStateOf<List<MenuAction>>(emptyList())
    var title by mutableStateOf<String?>(null)
    var at by mutableStateOf<Offset?>(null)

    /** The names that do not fit in what has this menu, which a finger reads at the top of it. */
    val names = mutableStateListOf<String>()
    var touched by mutableStateOf(false)

    /** Whether a long touch here opens the menu, so that nothing inside may take it. */
    var takesLongPress = false
}

internal val LocalContextMenu = staticCompositionLocalOf<ContextMenuHost?> { null }

/**
 * Makes [content] answer to the right button of the mouse and, with [longPress], to a long touch of a finger or a pen,
 * with its actions opening where the person pressed. The actions are [actions] or, when not given, those of the
 * [ActionMenu] inside. Turn [longPress] off where holding a finger already means something, as dragging on a board.
 */
@Composable
fun ContextMenuArea(
    modifier: Modifier = Modifier,
    actions: List<MenuAction>? = null,
    longPress: Boolean = true,
    content: @Composable () -> Unit,
) {
    val host = remember { ContextMenuHost() }
    val given by rememberUpdatedState(actions)
    val haptics = LocalHapticFeedback.current
    val takes = longPress && (actions ?: host.actions).isNotEmpty()
    SideEffect { host.takesLongPress = takes }
    val pressed = Modifier.pointerInput(longPress) {
        awaitEachGesture {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val down = event.changes.firstOrNull { it.changedToDown() } ?: return@awaitEachGesture
            if ((given ?: host.actions).isEmpty()) return@awaitEachGesture
            val asked = if (event.buttons.isSecondaryPressed) {
                true
            } else {
                longPress && down.type != PointerType.Mouse && held(down)
                    .also { if (it) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
            }
            if (asked) {
                host.at = down.position
                host.touched = down.type != PointerType.Mouse
                // The rest of the gesture is the menu's: what is under it must not take it as a click or a drag.
                down.consume()
                swallow()
            }
        }
    }
    Box(modifier.then(pressed), propagateMinConstraints = true) {
        CompositionLocalProvider(LocalContextMenu provides host, content = content)
        host.at?.let { at ->
            Box(Modifier.matchParentSize()) {
                Box(Modifier.offset { at.round() }) {
                    val names = host.names.takeIf { host.touched }.orEmpty()
                    MenuList(given ?: host.actions, host.title.takeIf { given == null }, names) { host.at = null }
                }
            }
        }
    }
}

/** Whether the pointer stays down and in place for as long as a long press takes, with nothing else claiming it. */
internal suspend fun AwaitPointerEventScope.held(down: PointerInputChange): Boolean =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        do {
            val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id }
            // A click takes the press itself; anything taken after it, as a scroll, ends the wait.
            val still = change != null && change.pressed &&
                (change.changedToDownIgnoreConsumed() || !change.isConsumed) &&
                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
        } while (still)
        false
    } == null

internal suspend fun AwaitPointerEventScope.swallow() {
    do {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
}

/** Runs [run] on a click of the middle button of the mouse, which closes a tab. */
@Composable
fun Modifier.onMiddleClick(run: () -> Unit): Modifier {
    val current by rememberUpdatedState(run)
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press && event.buttons.isTertiaryPressed) {
                    event.changes.forEach { it.consume() }
                    current()
                }
            }
        }
    }
}
