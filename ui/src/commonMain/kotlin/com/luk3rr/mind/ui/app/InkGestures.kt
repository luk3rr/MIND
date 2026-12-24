/*
 * Filename: InkGestures.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.luk3rr.mind.ui.reader.InkPoint
import com.luk3rr.mind.ui.reader.InkTool

/** How near the eraser, and a finger on a grip, must come, in dp. */
private const val ERASE_REACH = 8f
private const val SELECT_REACH = 14f

/**
 * The pen and the mouse in the writing mode: they draw on the page they went down on, and nothing else gets what they
 * do. It must come before every other handler of the pages. A finger is left alone, to scroll and zoom, except while
 * the pen or the mouse is down, so a palm resting on the screen moves nothing.
 */
internal fun Modifier.drawOnThePages(model: ReaderModel, density: Float) = pointerInput(model, density) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val down = if (model.ink.writing) event.drawingPress() else null
            if (down != null) {
                event.changes.forEach { it.consume() }
                follow(PageStroke(model, density, down), down, erasing(down, event))
            }
        }
    }
}

/** The pen or the mouse button that has just gone down, if any. */
private fun PointerEvent.drawingPress(): PointerInputChange? {
    val down = changes.firstOrNull { it.type != PointerType.Touch && it.changedToDownIgnoreConsumed() }
    val pressed = buttons.isPrimaryPressed || buttons.isSecondaryPressed
    return down?.takeUnless { it.type == PointerType.Mouse && !pressed }
}

/**
 * Whether the pointer erases now: the eraser end of a pen, a button of the pen or the right button of the mouse. A pen
 * that only touches the screen presses no button, and Android gives its side button as the primary one.
 */
private fun erasing(change: PointerInputChange, event: PointerEvent): Boolean {
    val buttons = event.buttons
    return change.type == PointerType.Eraser ||
        buttons.isSecondaryPressed ||
        (change.type == PointerType.Stylus && (buttons.isPrimaryPressed || buttons.isTertiaryPressed))
}

/**
 * What one press does, on the page it went down on. A press beside the pages starts nothing, and still does not reach
 * what is under it.
 */
private class PageStroke(private val model: ReaderModel, private val density: Float, down: PointerInputChange) {
    private val page = model.geometry.locate(down.position.x, down.position.y)?.page
    private val frame = page?.let(model.geometry::frameOf)
    private val size = page?.let { model.info?.pages?.getOrNull(it - 1) }
    private val onPage = frame != null && down.position.x in frame.left..(frame.left + frame.width) &&
        down.position.y in frame.top..(frame.top + frame.height)
    private var erase = false

    /** The point of the page under the pointer, held inside the page. */
    private fun point(at: Offset): InkPoint? {
        val spot = page?.takeIf { onPage }?.let { model.geometry.pointOn(it, at.x, at.y) }
        return if (spot == null || size == null) {
            null
        } else {
            InkPoint(spot.x.coerceIn(0.0, size.width).toFloat(), spot.y.coerceIn(0.0, size.height).toFloat())
        }
    }

    private fun reach(): Float {
        val dp = if (erase || model.ink.settings.tool == InkTool.ERASER) ERASE_REACH else SELECT_REACH
        return dp * density / (frame?.scale ?: 1f)
    }

    fun press(at: Offset, erasing: Boolean) {
        erase = erasing
        val start = point(at)
        if (page != null && start != null) model.ink.start(page, start, erase, reach())
    }

    fun move(at: Offset, erasing: Boolean) {
        val next = point(at) ?: return
        if (erasing != erase) {
            // The button was pressed or let go on the way: what was being done ends and the other starts.
            model.ink.finish()
            press(at, erasing)
        } else {
            model.ink.move(next, reach())
        }
    }

    fun lift() = model.ink.finish()

    fun giveUp() = model.ink.cancel()
}

private suspend fun AwaitPointerEventScope.follow(stroke: PageStroke, down: PointerInputChange, erase: Boolean) {
    stroke.press(down.position, erase)
    var finished = false
    try {
        while (!finished) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id }
            event.changes.forEach { it.consume() }
            if (change == null || !change.pressed) {
                stroke.lift()
                finished = true
            } else {
                stroke.move(change.position, erasing(change, event))
            }
        }
    } finally {
        if (!finished) stroke.giveUp()
    }
}
