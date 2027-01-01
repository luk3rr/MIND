/*
 * Filename: ResizeHandle.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How wide the strip that is held is: half a touch target, which with its whole height is easy to hit. */
internal val HANDLE_WIDTH: Dp = TOUCH_TARGET / 2

private val GRIP_WIDTH = 4.dp
private val GRIP_HEIGHT = 48.dp
private val KEY_STEP = 24.dp

/**
 * The edge of a panel that is [shown] wide, with at most [most] for it: dragging it changes the width, a double click
 * or tap goes back to the usual one, and with the focus the arrows and Enter do the same.
 */
@Composable
internal fun ResizeHandle(width: PanelWidth, shown: Dp, most: Dp, tag: String, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    var dragging by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(shown to most)

    fun key(event: KeyEvent): Boolean {
        val step = when (event.key) {
            Key.DirectionLeft -> -KEY_STEP
            Key.DirectionRight -> KEY_STEP
            Key.Enter -> null
            else -> return false
        }
        if (event.type == KeyEventType.KeyDown) {
            if (step == null) {
                width.reset()
            } else {
                width.drag(shown + step, most)
                width.keep()
            }
        }
        return true
    }

    Box(
        modifier.width(HANDLE_WIDTH).fillMaxHeight().testTag(tag)
            .semantics { contentDescription = "Largura do painel" }
            .pointerHoverIcon(RESIZE_CURSOR).hoverable(interaction)
            .onKeyEvent(::key).focusable(interactionSource = interaction)
            .pointerInput(width) { detectTapGestures(onDoubleTap = { width.reset() }) }
            .pointerInput(width) {
                // From where the drag began, so that going past a limit and back does not move the edge early.
                var wanted = 0.dp

                fun end() {
                    dragging = false
                    width.keep()
                }
                detectHorizontalDragGestures(
                    onDragStart = {
                        wanted = now.first
                        dragging = true
                    },
                    onDragEnd = ::end,
                    onDragCancel = ::end,
                ) { change, amount ->
                    change.consume()
                    wanted += amount.toDp()
                    width.drag(wanted, now.second)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val colors = MaterialTheme.colorScheme
        val ink = if (hovered || focused || dragging) colors.primary else colors.outline
        Box(Modifier.size(GRIP_WIDTH, GRIP_HEIGHT).clip(CircleShape).background(ink))
    }
}
