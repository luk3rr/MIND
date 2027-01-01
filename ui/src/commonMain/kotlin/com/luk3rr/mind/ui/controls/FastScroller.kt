/*
 * Filename: FastScroller.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** How wide the strip the scroller takes is; the list leaves it free. */
internal val SCROLLER_WIDTH: Dp = TOUCH_TARGET / 2

private val BAR_WIDTH = 6.dp
private val BAR_HEIGHT = 48.dp

/**
 * A bar at the side of a long grid, dragged by mouse or finger to cross it fast, on every platform; while it is held,
 * [label] says where the item at the top is. It shows only while there is something to scroll to.
 */
@Composable
internal fun FastScroller(state: LazyGridState, label: (Int) -> String, tag: String, modifier: Modifier = Modifier) {
    val scrollable by remember(state) { derivedStateOf { state.canScrollForward || state.canScrollBackward } }
    if (!scrollable) return
    val scope = rememberCoroutineScope()
    var held by remember { mutableStateOf<Float?>(null) }
    // Where the top of the grid is, from its start (0) to as far as it scrolls (1).
    val at by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val last = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(1)
            when {
                !state.canScrollForward -> 1f
                else -> (state.firstVisibleItemIndex.toFloat() / last).coerceIn(0f, 1f)
            }
        }
    }
    val say by rememberUpdatedState(label)
    BoxWithConstraints(modifier.fillMaxHeight()) {
        val density = LocalDensity.current
        val track = maxHeight - BAR_HEIGHT
        val place = held ?: at
        Box(
            Modifier.align(Alignment.TopEnd).width(SCROLLER_WIDTH).fillMaxHeight().testTag(tag)
                .semantics { contentDescription = "Rolagem rápida" }
                .pointerInput(state, density) {
                    awaitEachGesture {
                        fun go(y: Float) {
                            val travel = size.height - BAR_HEIGHT.toPx()
                            val to = if (travel <= 0f) 0f else ((y - BAR_HEIGHT.toPx() / 2) / travel).coerceIn(0f, 1f)
                            held = to
                            val items = state.layoutInfo.totalItemsCount
                            if (items > 0) scope.launch { state.scrollToItem((to * (items - 1)).roundToInt()) }
                        }
                        val down = awaitFirstDown()
                        down.consume()
                        go(down.position.y)
                        drag(down.id) {
                            it.consume()
                            go(it.position.y)
                        }
                        held = null
                    }
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            val colors = MaterialTheme.colorScheme
            Box(
                Modifier.offset(y = track * place).width(BAR_WIDTH).height(BAR_HEIGHT).clip(CircleShape)
                    .background(if (held != null) colors.primary else colors.outline),
            )
        }
        held?.let {
            val colors = MaterialTheme.colorScheme
            Text(
                say(state.firstVisibleItemIndex),
                Modifier.align(Alignment.TopEnd).padding(end = SCROLLER_WIDTH).offset(y = track * it)
                    .clip(CONTROL_SHAPE).background(colors.primary).padding(horizontal = Space.s, vertical = Space.xs)
                    .testTag("$tag-label"),
                color = colors.onPrimary,
            )
        }
    }
}
