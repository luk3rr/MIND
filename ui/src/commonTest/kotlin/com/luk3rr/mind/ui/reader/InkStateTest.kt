/*
 * Filename: InkStateTest.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.reader

import com.luk3rr.mind.core.ink.InkKind
import com.luk3rr.mind.core.ink.InkMark
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val REACH = 5f

/** Drawing, erasing, selecting and the history, with no screen. */
class InkStateTest {
    private val saved = mutableListOf<List<InkMark>>()
    private var clock = 0
    private val ink = InkState(now = { "t${(clock++).toString().padStart(3, '0')}" }) { saved += it }

    private fun drag(vararg points: Pair<Float, Float>, erase: Boolean = false, page: Int = 1) {
        val path = points.map { InkPoint(it.first, it.second) }
        ink.start(page, path.first(), erase, REACH)
        path.drop(1).forEach { ink.move(it, REACH) }
        ink.finish()
    }

    private fun tool(tool: InkTool) = ink.choose(tool)

    @Test
    fun aStrokeIsKeptUndoneAndDoneAgain() {
        drag(10f to 10f, 50f to 10f, 90f to 10f)
        val mark = ink.visible(1).single()
        assertEquals(listOf(10f, 10f, 50f, 10f, 90f, 10f), mark.shape.points)
        assertEquals(listOf(listOf(mark)), saved)
        ink.undo()
        assertEquals(emptyList(), ink.visible(1))
        assertTrue(saved.last().single().deleted)
        ink.redo()
        assertEquals(listOf(mark), ink.visible(1))
        assertFalse(saved.last().single().deleted)
    }

    @Test
    fun theEraserRemovesWholeMarksOnItsWayAndOneUndoBringsThemBack() {
        drag(10f to 10f, 90f to 10f)
        drag(10f to 40f, 90f to 40f)
        drag(10f to 90f, 90f to 90f)
        // A jump from above the first to below the second crosses both, though no event falls on them.
        drag(50f to 0f, 50f to 60f, erase = true)
        assertEquals(1, ink.visible(1).size)
        ink.undo()
        assertEquals(3, ink.visible(1).size)
    }

    @Test
    fun aGivenUpGestureChangesNothing() {
        drag(10f to 10f, 90f to 10f)
        ink.start(1, InkPoint(50f, 10f), erase = true, reach = REACH)
        assertEquals(emptyList(), ink.visible(1))
        ink.cancel()
        assertEquals(1, ink.visible(1).size)
        assertEquals(1, saved.size)
    }

    @Test
    fun aShapeIsTwoCornersAndATapMakesNone() {
        tool(InkTool.RECTANGLE)
        drag(10f to 10f)
        assertEquals(emptyList(), ink.visible(1))
        drag(10f to 10f, 30f to 20f, 60f to 50f)
        val shape = ink.visible(1).single().shape
        assertEquals(InkKind.RECTANGLE, shape.kind)
        assertEquals(listOf(10f, 10f, 60f, 50f), shape.points)
        assertTrue(shape.touches(InkPoint(60f, 30f), 1f))
        assertFalse(shape.touches(InkPoint(35f, 30f), 1f))
    }

    @Test
    fun aMarkIsSelectedMovedResizedAndDeleted() {
        tool(InkTool.RECTANGLE)
        drag(10f to 10f, 60f to 50f)
        tool(InkTool.SELECT)
        drag(10f to 30f, 30f to 30f)
        assertEquals(listOf(30f, 10f, 80f, 50f), ink.visible(1).single().shape.points)
        // The grip of the corner at the bottom right.
        drag(80f to 50f, 130f to 90f)
        assertEquals(listOf(30f, 10f, 130f, 90f), ink.visible(1).single().shape.points)
        ink.deleteSelection()
        assertEquals(emptyList(), ink.visible(1))
        ink.undo()
        ink.undo()
        ink.undo()
        assertEquals(listOf(10f, 10f, 60f, 50f), ink.visible(1).single().shape.points)
    }

    @Test
    fun anAreaSelectsOnlyWhatIsWhollyInside() {
        drag(10f to 10f, 20f to 20f)
        drag(30f to 30f, 200f to 30f)
        tool(InkTool.SELECT)
        drag(0f to 0f, 100f to 100f)
        assertEquals(1, ink.selection?.uids?.size)
        drag(300f to 300f)
        assertNull(ink.selection)
    }

    @Test
    fun clearingAPageLeavesTheOthersAndCanBeUndone() {
        drag(10f to 10f, 90f to 10f)
        drag(10f to 40f, 90f to 40f)
        drag(10f to 10f, 90f to 10f, page = 2)
        ink.clearPage(1)
        assertEquals(0, ink.visible(1).size)
        assertEquals(1, ink.visible(2).size)
        ink.undo()
        assertEquals(2, ink.visible(1).size)
    }

    @Test
    fun temporaryInkIsShownButNeverSaved() {
        ink.settings.temporary = true
        drag(10f to 10f, 90f to 10f)
        assertEquals(1, ink.visible(1).size)
        assertTrue(saved.isEmpty())
        assertFalse(ink.canUndo)
        ink.expire(ink.temporary.single().uid)
        assertEquals(0, ink.visible(1).size)
    }
}
