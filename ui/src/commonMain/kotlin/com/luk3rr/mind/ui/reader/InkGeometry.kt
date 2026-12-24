/*
 * Filename: InkGeometry.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.reader

import com.luk3rr.mind.core.ink.InkKind
import com.luk3rr.mind.core.ink.InkShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val ELLIPSE_SIDES = 48

/** A point of a page, in its points. */
data class InkPoint(val x: Float, val y: Float)

/** A box of a page with its sides along the page; never of negative size. */
data class InkBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun contains(point: InkPoint, slack: Float = 0f): Boolean =
        point.x >= left - slack && point.x <= right + slack && point.y >= top - slack && point.y <= bottom + slack

    fun contains(other: InkBox): Boolean =
        other.left >= left && other.top >= top && other.right <= right && other.bottom <= bottom

    fun union(other: InkBox) =
        InkBox(min(left, other.left), min(top, other.top), max(right, other.right), max(bottom, other.bottom))

    companion object {
        fun of(a: InkPoint, b: InkPoint) = InkBox(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))
    }
}

val InkKind.isShape: Boolean get() = this != InkKind.PEN && this != InkKind.HIGHLIGHTER

val InkShape.pointList: List<InkPoint>
    get() = List(points.size / 2) { InkPoint(points[it * 2], points[it * 2 + 1]) }

/** The line a mark draws: the path of a stroke, or the outline of a shape, closed by repeating its first point. */
fun InkShape.outline(): List<InkPoint> {
    val own = pointList
    if (!kind.isShape || own.size < 2) return own
    val box = InkBox.of(own.first(), own.last())
    val middle = (box.left + box.right) / 2
    val corners = when (kind) {
        InkKind.RECTANGLE -> listOf(
            InkPoint(box.left, box.top),
            InkPoint(box.right, box.top),
            InkPoint(box.right, box.bottom),
            InkPoint(box.left, box.bottom),
        )

        InkKind.TRIANGLE -> listOf(
            InkPoint(middle, box.top),
            InkPoint(box.right, box.bottom),
            InkPoint(box.left, box.bottom),
        )

        else -> List(ELLIPSE_SIDES) {
            val angle = 2 * PI * it / ELLIPSE_SIDES
            InkPoint(
                middle + box.width / 2 * cos(angle).toFloat(),
                (box.top + box.bottom) / 2 + box.height / 2 * sin(angle).toFloat(),
            )
        }
    }
    return corners + corners.first()
}

fun InkShape.bounds(): InkBox {
    val line = pointList
    if (line.isEmpty()) return InkBox(0f, 0f, 0f, 0f)
    return InkBox(line.minOf { it.x }, line.minOf { it.y }, line.maxOf { it.x }, line.maxOf { it.y })
}

private fun distanceToSegment(point: InkPoint, a: InkPoint, b: InkPoint): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val length = dx * dx + dy * dy
    val along = if (length == 0f) 0f else (((point.x - a.x) * dx + (point.y - a.y) * dy) / length).coerceIn(0f, 1f)
    return hypot(point.x - a.x - along * dx, point.y - a.y - along * dy)
}

/** Whether a circle of [radius] at [point] touches the line of the mark; the inside of a shape is not its line. */
fun InkShape.touches(point: InkPoint, radius: Float): Boolean {
    val line = outline()
    val reach = radius + width / 2
    if (line.size == 1) return hypot(point.x - line[0].x, point.y - line[0].y) <= reach
    return (1 until line.size).any { distanceToSegment(point, line[it - 1], line[it]) <= reach }
}

private fun InkShape.mapPoints(map: (InkPoint) -> InkPoint): InkShape =
    copy(points = pointList.flatMap { point -> map(point).let { listOf(it.x, it.y) } })

fun InkShape.movedBy(dx: Float, dy: Float): InkShape = mapPoints { InkPoint(it.x + dx, it.y + dy) }

/** The mark as it is when the box [from] that holds it is stretched into [to]. */
fun InkShape.resized(from: InkBox, to: InkBox): InkShape {
    val across = if (from.width == 0f) 1f else to.width / from.width
    val down = if (from.height == 0f) 1f else to.height / from.height
    return mapPoints { InkPoint(to.left + (it.x - from.left) * across, to.top + (it.y - from.top) * down) }
}

/** One of the eight grips of a box: -1, 0 or 1 across and down, never both 0. */
data class InkHandle(val across: Int, val down: Int) {
    fun at(box: InkBox) = InkPoint(
        box.left + box.width * (across + 1) / 2,
        box.top + box.height * (down + 1) / 2,
    )

    /** The box with the sides of this grip taken to [point], never thinner than [smallest]. */
    fun drag(box: InkBox, point: InkPoint, smallest: Float) = InkBox(
        if (across < 0) min(point.x, box.right - smallest) else box.left,
        if (down < 0) min(point.y, box.bottom - smallest) else box.top,
        if (across > 0) max(point.x, box.left + smallest) else box.right,
        if (down > 0) max(point.y, box.top + smallest) else box.bottom,
    )

    companion object {
        val ALL = listOf(-1, 0, 1).flatMap { across ->
            listOf(-1, 0, 1).map { down -> InkHandle(across, down) }
        }.filter { it.across != 0 || it.down != 0 }
    }
}
