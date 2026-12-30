/*
 * Filename: PlanQueue.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.ui.controls.HorizontalScrollbar
import com.luk3rr.mind.ui.controls.NameTip
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.rememberCutText
import com.luk3rr.mind.ui.controls.withLetters
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlin.math.roundToInt

private val CHIP_MAX_WIDTH = 220.dp
private val FADE = 28.dp
private val WHEEL_STEP = 56.dp
private val DASH = 4.dp

/**
 * The subjects side by side. It opens with the current one in the middle; a fade shows the side that has more, the
 * wheel of a mouse scrolls it and the arrow keys walk from one subject to the next.
 */
@Composable
internal fun QueueRow(plan: PlanView, openBoard: (String) -> Unit, modifier: Modifier) {
    val scroll = rememberScrollState()
    var viewport by remember { mutableIntStateOf(0) }
    var middle by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(plan.current?.uid, viewport, middle) {
        middle?.let { scroll.scrollTo(it - viewport / 2) }
    }
    val fade = LocalPalette.current.frame
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().onSizeChanged { viewport = it.width }.fadingEdges(scroll, fade)
                .wheelAcross(scroll).horizontalScroll(scroll).testTag("band-queue"),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            plan.queue.forEachIndexed { index, subject ->
                val place = if (subject.current) {
                    Modifier.onGloballyPositioned {
                        middle = (it.positionInParent().x + it.size.width / 2).roundToInt()
                    }
                } else {
                    Modifier
                }
                BandSubject(subject, subject.uid == plan.next?.uid, place, openBoard)
                Text(if (index < plan.queue.lastIndex) "→" else "↻", color = LocalPalette.current.muted)
            }
        }
        HorizontalScrollbar(scroll, Modifier.fillMaxWidth())
    }
}

private fun Modifier.fadingEdges(scroll: ScrollState, color: Color): Modifier = drawWithContent {
    drawContent()
    val width = FADE.toPx()
    if (scroll.canScrollBackward) {
        drawRect(Brush.horizontalGradient(listOf(color, Color.Transparent), 0f, width), size = Size(width, size.height))
    }
    if (scroll.canScrollForward) {
        drawRect(
            Brush.horizontalGradient(listOf(Color.Transparent, color), size.width - width, size.width),
            topLeft = Offset(size.width - width, 0f),
            size = Size(width, size.height),
        )
    }
}

/** A mouse wheel only turns up and down, which here moves along the row. */
private fun Modifier.wheelAcross(scroll: ScrollState): Modifier = pointerInput(scroll) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type != PointerEventType.Scroll || scroll.maxValue == 0) continue
            event.changes.filterNot { it.isConsumed }.forEach { change ->
                scroll.dispatchRawDelta((change.scrollDelta.x + change.scrollDelta.y) * WHEEL_STEP.toPx())
                change.consume()
            }
        }
    }
}

@Composable
private fun BandSubject(subject: SubjectView, next: Boolean, modifier: Modifier, openBoard: (String) -> Unit) {
    val palette = LocalPalette.current
    val focus = LocalFocusManager.current
    val shape = RoundedCornerShape(Corners.control)
    val outline = when {
        subject.current -> Modifier.border(2.dp, palette.accent, shape)
        next -> Modifier.dashedBorder(palette.accent)
        else -> Modifier.border(1.dp, palette.line, shape)
    }
    Column(
        modifier.widthIn(max = CHIP_MAX_WIDTH.withLetters()).clip(shape)
            .background(if (subject.current) palette.raised else palette.panel).then(outline)
            .onPreviewKeyEvent { event ->
                val to = when (event.key) {
                    Key.DirectionLeft -> FocusDirection.Left
                    Key.DirectionRight -> FocusDirection.Right
                    else -> null
                }
                if (to != null && event.type == KeyEventType.KeyDown) focus.moveFocus(to)
                to != null
            }
            .clickable(role = Role.Button) { openBoard(subject.uid) }
            .heightIn(min = TOUCH_TARGET).padding(horizontal = Space.m, vertical = Space.xs)
            .testTag("band-${subject.uid}"),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            if (next) Text("a seguir ·", color = palette.accent, style = MaterialTheme.typography.bodySmall)
            Text(
                if (subject.current) "● atual" else seenLabel(subject.daysSinceSeen),
                color = if (subject.current) palette.accent else palette.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
            )
        }
        val cut = rememberCutText(subject.title)
        NameTip(subject.title, cut) {
            Text(
                subject.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = cut::read,
            )
        }
    }
}

private fun Modifier.dashedBorder(color: Color): Modifier = drawWithContent {
    drawContent()
    val line = 1.dp.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(line / 2, line / 2),
        size = Size(size.width - line, size.height - line),
        cornerRadius = CornerRadius(Corners.control.toPx()),
        style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH.toPx(), DASH.toPx()))),
    )
}
