/*
 * Filename: BoardDrag.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.luk3rr.mind.core.planning.TaskView

/** A task being carried from one lane to another with the mouse. */
internal class BoardDrag(private val drop: (task: TaskView, laneUid: String) -> Unit) {
    private val lanes = mutableMapOf<String, Rect>()
    var task: TaskView? by mutableStateOf(null)
        private set

    /** The lane under the pointer, other than the one the task comes from. */
    var over: String? by mutableStateOf(null)
        private set

    fun lane(uid: String): Modifier = Modifier.onGloballyPositioned { lanes[uid] = it.boundsInWindow() }

    fun carry(carried: TaskView, pointer: Offset) {
        task = carried
        over = lanes.entries.firstOrNull { it.key != carried.laneUid && it.value.contains(pointer) }?.key
    }

    fun release(completed: Boolean) {
        val carried = task
        val target = over
        task = null
        over = null
        if (completed && carried != null && target != null) drop(carried, target)
    }
}

/**
 * Lets a card be dragged with the mouse. A finger scrolls the board instead, and moves a task with the button of the
 * card.
 */
@Composable
internal fun Modifier.draggedBy(drag: BoardDrag, task: TaskView, enabled: Boolean): Modifier {
    var place: LayoutCoordinates? by remember { mutableStateOf(null) }
    val carried by rememberUpdatedState(task)
    if (!enabled) return this
    return onGloballyPositioned { place = it }.pointerInput(drag) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type != PointerType.Mouse) return@awaitEachGesture
            fun carry(local: Offset) = place?.let { drag.carry(carried, it.localToWindow(local)) }
            val start = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                ?: return@awaitEachGesture
            carry(start.position)
            var completed = false
            try {
                completed = drag(start.id) {
                    it.consume()
                    carry(it.position)
                }
            } finally {
                drag.release(completed)
            }
        }
    }
}
