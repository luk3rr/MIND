/*
 * Filename: AnnotationHistoryTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AnnotationHistoryTest {
    private fun history(vararg onPage: String) =
        AnnotationHistory<String>().also { h -> onPage.forEach { h.add(0, it) } }

    @Test
    fun drawingAddsStrokesInOrderPerPage() {
        val h = history("a", "b")
        h.add(1, "c")
        assertEquals(listOf("a", "b"), h.strokes(0))
        assertEquals(listOf("c"), h.strokes(1))
        assertTrue(h.strokes(7).isEmpty())
    }

    @Test
    fun undoRemovesTheLastStroke() {
        val h = history("a", "b")
        assertTrue(h.undo())
        assertEquals(listOf("a"), h.strokes(0))
    }

    @Test
    fun erasingRemovesOnlyTheTargetsAndUndoRestoresTheirPlaces() {
        val h = history("a", "b", "c", "d")
        h.erase(0, listOf("b", "d"))
        assertEquals(listOf("a", "c"), h.strokes(0))
        h.undo()
        assertEquals(listOf("a", "b", "c", "d"), h.strokes(0))
    }

    @Test
    fun erasingNothingIsNotAnAction() {
        val h = history("a")
        h.erase(0, listOf("zzz"))
        h.erase(0, emptyList())
        h.undo()
        assertTrue(h.strokes(0).isEmpty())
        assertFalse(h.canUndo)
    }

    @Test
    fun undoWalksBackThroughMixedActionsAndStopsAtTheStart() {
        val h = history("a")
        h.erase(0, listOf("a"))
        h.add(0, "b")
        assertTrue(h.undo())
        assertTrue(h.strokes(0).isEmpty())
        assertTrue(h.undo())
        assertEquals(listOf("a"), h.strokes(0))
        assertTrue(h.undo())
        assertTrue(h.strokes(0).isEmpty())
        assertFalse(h.undo())
    }

    @Test
    fun undoOnTheOtherPageDoesNotTouchThisOne() {
        val h = history("a")
        h.add(1, "x")
        h.undo()
        assertEquals(listOf("a"), h.strokes(0))
        assertTrue(h.strokes(1).isEmpty())
    }
}
