/*
 * Filename: InkCanvas.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.ink.InkKind
import com.luk3rr.mind.core.ink.InkShape
import com.luk3rr.mind.ui.reader.InkBox
import com.luk3rr.mind.ui.reader.InkHandle
import com.luk3rr.mind.ui.reader.InkState
import com.luk3rr.mind.ui.reader.isShape
import com.luk3rr.mind.ui.reader.outline
import com.luk3rr.mind.ui.theme.InkColors
import kotlinx.coroutines.delay

/** The glow of a mark is a few wider and fainter lines under it, which every platform draws the same way. */
private val GLOW_LAYERS = listOf(1f to 0.12f, 0.6f to 0.18f, 0.3f to 0.28f)
private const val FADE_MS = 800
private const val MILLIS = 1_000L

/** The line of a mark, smoothed through the middle of its points when it was drawn by hand. */
private fun pathOf(shape: InkShape): Path {
    val line = shape.outline()
    val path = Path()
    if (line.isEmpty()) return path
    path.moveTo(line[0].x, line[0].y)
    if (line.size == 1) {
        path.lineTo(line[0].x, line[0].y)
    } else if (shape.kind.isShape || line.size == 2) {
        line.drop(1).forEach { path.lineTo(it.x, it.y) }
    } else {
        for (index in 1 until line.size - 1) {
            val next = line[index + 1]
            path.quadraticTo(line[index].x, line[index].y, (line[index].x + next.x) / 2, (line[index].y + next.y) / 2)
        }
        path.lineTo(line.last().x, line.last().y)
    }
    return path
}

private fun DrawScope.ink(shape: InkShape, path: Path, fade: Float) {
    fun stroke(width: Float) = Stroke(
        width,
        cap = if (shape.kind == InkKind.HIGHLIGHTER) StrokeCap.Butt else StrokeCap.Round,
        join = StrokeJoin.Round,
    )
    if (shape.glow > 0f) {
        GLOW_LAYERS.forEach { (spread, strength) ->
            drawPath(
                path,
                InkColors.of(shape.color, shape.alpha * strength * fade),
                style = stroke(shape.width + shape.glow * spread * 2),
            )
        }
    }
    drawPath(path, InkColors.of(shape.color, shape.alpha * fade), style = stroke(shape.width))
}

/** The marks of one page over its picture; [width] is the width of the page in its points. */
@Composable
internal fun InkLayer(ink: InkState, page: Int, width: Float) {
    // The line of each mark is built once: a page with many of them is painted again while one is being drawn.
    val paths = remember(page) { HashMap<InkShape, Path>() }
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize().testTag("ink-page-$page")) {
        val zoom = size.width / width
        val marks = ink.visible(page)
        scale(zoom, pivot = Offset.Zero) {
            marks.forEach { mark ->
                val path = paths.getOrPut(mark.shape) { pathOf(mark.shape) }
                ink(mark.shape, path, ink.fading[mark.uid] ?: 1f)
            }
        }
        if (paths.size > marks.size * 2) paths.keys.retainAll(marks.map { it.shape }.toSet())
        ink.selection?.takeIf { it.page == page }?.let { ink.selectionBox() }?.let { box ->
            frame(box, zoom, accent)
            InkHandle.ALL.forEach {
                val at = it.at(box)
                drawCircle(accent, HANDLE_RADIUS.toPx(), Offset(at.x * zoom, at.y * zoom))
            }
        }
        ink.area?.takeIf { it.first == page }?.let { frame(it.second, zoom, accent) }
    }
}

private val HANDLE_RADIUS = 5.dp
private val DASH = 6.dp

private fun DrawScope.frame(box: InkBox, zoom: Float, color: androidx.compose.ui.graphics.Color) {
    val dash = DASH.toPx()
    drawRect(
        color,
        Offset(box.left * zoom, box.top * zoom),
        Size(box.width * zoom, box.height * zoom),
        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
    )
}

/** Takes each temporary mark away when its time is over, fading it at the end. */
@Composable
internal fun InkTimers(ink: InkState) {
    ink.temporary.forEach { mark ->
        key(mark.uid) {
            LaunchedEffect(mark.uid) {
                delay((ink.settings.seconds * MILLIS - FADE_MS).coerceAtLeast(0))
                animate(1f, 0f, animationSpec = tween(FADE_MS)) { value, _ -> ink.fading[mark.uid] = value }
                ink.expire(mark.uid)
            }
        }
    }
}
