/*
 * Filename: TextSelectionTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.contract.LayoutLine
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.ui.app.PageFrame
import com.luk3rr.mind.ui.app.PageGeometry
import com.luk3rr.mind.ui.app.TextPos
import com.luk3rr.mind.ui.app.TextSelection
import com.luk3rr.mind.ui.app.lineAt
import com.luk3rr.mind.ui.app.placeAt
import com.luk3rr.mind.ui.app.wordAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A line of characters ten points wide, starting at [x], [height] tall. */
private fun line(text: String, y: Double, x: Double = 50.0, height: Double = 12.0) =
    LayoutLine(text, List(text.length + 1) { x + it * 10.0 }, y, height)

private fun page(vararg lines: LayoutLine) = PageLayout(595.0, 842.0, lines.toList(), false)

private val FIRST = page(line("Primeira linha", 50.0), line("com a Função", 70.0), line("e fim", 90.0))
private val SECOND = page(line("segue na outra", 50.0), line("página inteira", 70.0))

class TextSelectionTest {
    @Test
    fun aPointGivesTheClosestBorderOfTheLineThatHoldsIt() {
        assertEquals(TextPos(1, 0, 0), placeAt(FIRST, 1, 52.0, 55.0))
        assertEquals(TextPos(1, 0, 3), placeAt(FIRST, 1, 78.0, 55.0))
        assertEquals(TextPos(1, 1, 12), placeAt(FIRST, 1, 400.0, 75.0), "past the end of the line")
        assertEquals(TextPos(1, 0, 0), placeAt(FIRST, 1, -30.0, 55.0), "before the start of it")
    }

    @Test
    fun aPointBetweenOrOutsideLinesTakesTheNearestLine() {
        assertEquals(1, placeAt(FIRST, 1, 60.0, 68.5)?.line)
        assertEquals(0, placeAt(FIRST, 1, 60.0, 2.0)?.line)
        assertEquals(2, placeAt(FIRST, 1, 60.0, 800.0)?.line)
        assertNull(placeAt(page(), 1, 0.0, 0.0))
    }

    @Test
    fun amongLinesAtTheSameHeightTheNearestAlongWins() {
        val columns = page(line("coluna esquerda", 50.0, x = 40.0), line("coluna direita", 50.0, x = 320.0))
        assertEquals(0, placeAt(columns, 1, 100.0, 55.0)?.line)
        assertEquals(1, placeAt(columns, 1, 400.0, 55.0)?.line)
    }

    @Test
    fun theSelectionBoxesFollowTheLinesAndTheirParts() {
        val selection = TextSelection(TextPos(1, 0, 8), TextPos(1, 2, 2))
        val boxes = selection.boxesOn(1, FIRST)
        assertEquals(3, boxes.size)
        assertEquals(PageBox(130.0, 50.0, 60.0, 12.0), boxes[0])
        assertEquals(PageBox(50.0, 70.0, 120.0, 12.0), boxes[1])
        assertEquals(PageBox(50.0, 90.0, 20.0, 12.0), boxes[2])
        assertTrue(selection.boxesOn(2, SECOND).isEmpty())
    }

    @Test
    fun theOrderOfTheEndsDoesNotMatter() {
        val forward = TextSelection(TextPos(1, 0, 2), TextPos(1, 1, 3))
        val backward = TextSelection(TextPos(1, 1, 3), TextPos(1, 0, 2))
        val layouts = mapOf(1 to FIRST)
        assertEquals(forward.textIn(layouts), backward.textIn(layouts))
        assertEquals("imeira linha com", forward.textIn(layouts))
    }

    @Test
    fun aSelectionAcrossPagesTakesTheWholeOnesInTheMiddleAndJoinsWithSpaces() {
        val third = page(line("terceira", 50.0))
        val selection = TextSelection(TextPos(1, 2, 0), TextPos(3, 0, 5))
        val layouts = mapOf(1 to FIRST, 2 to SECOND, 3 to third)
        assertEquals("e fim segue na outra página inteira terce", selection.textIn(layouts))
        assertEquals(1..3, selection.pages)
        assertEquals(2, selection.boxesOn(2, SECOND).size)
    }

    @Test
    fun aWordIsTheRunOfLettersAndASpaceSelectsNothing() {
        assertEquals("Função", text(wordAt(FIRST, TextPos(1, 1, 8))))
        assertEquals("Função", text(wordAt(FIRST, TextPos(1, 1, 6)).also { assertEquals(6, it.start.offset) }))
        assertEquals("linha", text(wordAt(FIRST, TextPos(1, 0, 14))), "at the very end of the line")
        assertTrue(wordAt(FIRST, TextPos(1, 1, 9)).let { it.isEmpty || text(it) == "Função" })
        assertTrue(wordAt(page(line("a  b", 50.0)), TextPos(1, 0, 2)).isEmpty)
    }

    @Test
    fun aLineIsTheWholeLine() {
        assertEquals("com a Função", text(lineAt(FIRST, TextPos(1, 1, 4))))
    }

    @Test
    fun extendingKeepsTheAnchor() {
        val selection = TextSelection(TextPos(1, 0, 2), TextPos(1, 0, 4)).extendedTo(TextPos(2, 1, 3))
        assertEquals(TextPos(1, 0, 2), selection.anchor)
        assertEquals(TextPos(2, 1, 3), selection.end)
    }

    private fun text(selection: TextSelection) = selection.textIn(mapOf(1 to FIRST))
}

class PageGeometryTest {
    private val geometry = PageGeometry().apply {
        place(1, PageFrame(100f, 0f, 400f, 560f, 1f))
        place(2, PageFrame(100f, 576f, 400f, 560f, 1f))
    }

    @Test
    fun aPositionIsAPageAndAPointOfIt() {
        val spot = assertNotNull(geometry.locate(150f, 626f))
        assertEquals(2, spot.page)
        assertEquals(50.0, spot.x)
        assertEquals(50.0, spot.y)
        val onPage1 = assertNotNull(geometry.pointOn(1, 150f, 626f))
        assertEquals(626.0, onPage1.y, "a point of another page is told in the page asked for")
        assertNull(geometry.pointOn(7, 150f, 626f))
    }

    @Test
    fun theGapBetweenPagesBelongsToTheNearestOne() {
        assertEquals(1, geometry.locate(150f, 565f)?.page)
        assertEquals(2, geometry.locate(150f, 572f)?.page)
        assertEquals(2, geometry.locate(150f, 5000f)?.page)
    }

    @Test
    fun theScaleTurnsPixelsIntoPoints() {
        val zoomed = PageGeometry().apply { place(3, PageFrame(0f, 100f, 800f, 1000f, 2f)) }
        val spot = assertNotNull(zoomed.locate(200f, 300f))
        assertEquals(100.0, spot.x)
        assertEquals(100.0, spot.y)
        assertNull(PageGeometry().locate(0f, 0f))
    }

    @Test
    fun theEdgesPushTheScrollAndTheMiddleDoesNot() {
        geometry.areaHeight = 600f
        assertEquals(0f, geometry.overshoot(300f, 40f))
        assertTrue(geometry.overshoot(5f, 40f) < 0f)
        assertTrue(geometry.overshoot(595f, 40f) > 0f)
        assertEquals(40f, geometry.overshoot(900f, 40f))
    }
}
