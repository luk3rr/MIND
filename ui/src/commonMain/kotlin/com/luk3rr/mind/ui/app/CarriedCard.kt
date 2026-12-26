/*
 * Filename: CarriedCard.kt
 * Created on: December 23, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.TaskView
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette

private const val SETTLE_MS = 200
private const val LIFTED_SCALE = 0.04f
private const val LIFTED_TILT = 1.5f
private val LIFTED_SHADOW = 12.dp

/** The space opened in a lane for the carried card. */
@Composable
internal fun DragGap(drag: BoardDrag) {
    val accent = LocalPalette.current.accent
    val height = with(LocalDensity.current) { drag.size.height.toDp() }
    Box(
        Modifier.fillMaxWidth().height(height)
            .onGloballyPositioned { drag.gap = it.positionInWindow() }
            .drawBehind {
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                drawRoundRect(
                    accent,
                    cornerRadius = CornerRadius(Corners.control.toPx()),
                    style = Stroke(2.dp.toPx(), pathEffect = dash),
                )
            }
            .testTag("drag-gap"),
    )
}

/**
 * The card in the hand, above the board: it follows the pointer and, once let go, settles into the space before the
 * change is written.
 */
@Composable
internal fun CarriedCard(
    model: PlanningModel,
    drag: BoardDrag,
    /** The lanes "Mover para" offers on the carried card. */
    board: List<LaneView> = drag.lanes,
    done: (
        TaskView,
    ) -> Boolean = { task -> drag.lanes.firstOrNull { it.uid == task.laneUid }?.state == LaneState.DONE },
    /** What writes the place where the card settled. */
    land: suspend (Landing) -> Unit = { model.boards.place(it.taskUid, it.laneUid, it.place) },
) {
    val task = drag.task ?: return
    var settled: Animatable<Offset, *>? by remember(task.uid) { mutableStateOf(null) }
    LaunchedEffect(task.uid, drag.settling) {
        if (!drag.settling) return@LaunchedEffect
        val path = Animatable(drag.pointer - drag.grip, Offset.VectorConverter)
        settled = path
        // The space may have just gone back where the card came from: let it be laid out first.
        withFrameNanos {}
        path.animateTo(drag.gap, tween(SETTLE_MS))
        drag.landing()?.let { land(it) }
        drag.clear()
        settled = null
    }
    val lift by animateFloatAsState(if (drag.settling) 0f else 1f, tween(SETTLE_MS))
    val width = with(LocalDensity.current) { drag.size.width.toDp() }
    CardFace(
        model,
        task,
        done(task),
        Modifier
            .offset { ((settled?.value ?: (drag.pointer - drag.grip)) - drag.origin).round() }
            .width(width)
            .graphicsLayer {
                scaleX = 1f + LIFTED_SCALE * lift
                scaleY = 1f + LIFTED_SCALE * lift
                rotationZ = LIFTED_TILT * lift
            }
            .shadow(LIFTED_SHADOW * lift, RoundedCornerShape(Corners.control))
            .testTag("carried-card"),
        board = board,
    )
}
