/*
 * Filename: PageLayoutsTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reader

import com.luk3rr.mind.core.contract.PageBox
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun glyph(ch: String, x: Double, line: Int = 1, width: Double = 10.0, y: Double = 20.0) =
    Glyph(ch, PageBox(x, y, width, 12.0), line)

private fun space(line: Int = 1) = Glyph(" ", null, line)

/** The characters of a page as positions to select text with. */
class PageLayoutsTest {
    @Test
    fun everyCharacterHasABorderAndTheLineHasOneMoreThanItHasCharacters() {
        val lines = pageLayout(listOf(glyph("a", 10.0), glyph("b", 20.0), glyph("c", 30.0), space()))
        val line = lines.single()
        assertEquals("abc", line.text)
        assertEquals(listOf(10.0, 20.0, 30.0, 40.0), line.edges)
        assertEquals(20.0, line.y)
        assertEquals(12.0, line.height)
    }

    @Test
    fun aSpaceTakesTheGapBetweenTheWords() {
        val glyphs = listOf(glyph("a", 10.0), space(), glyph("b", 30.0), space())
        val line = pageLayout(glyphs).single()
        assertEquals("a b", line.text)
        assertEquals(listOf(10.0, 20.0, 30.0, 40.0), line.edges)
    }

    @Test
    fun theLettersOfALigatureShareItsBox() {
        val box = PageBox(10.0, 20.0, 20.0, 12.0)
        val line = pageLayout(listOf(Glyph("f", box, 1), Glyph("i", box, 1), glyph("x", 30.0))).single()
        assertEquals("fix", line.text)
        assertEquals(listOf(10.0, 20.0, 30.0, 40.0), line.edges)
    }

    @Test
    fun linesStayApartAndTheOnesWithNothingToSeeAreLeftOut() {
        val glyphs = listOf(
            glyph("a", 10.0, line = 1),
            space(1),
            glyph("b", 10.0, line = 2, y = 40.0),
            space(2),
            space(3),
        )
        val lines = pageLayout(glyphs)
        assertEquals(listOf("a", "b"), lines.map { it.text })
        assertEquals(listOf(20.0, 40.0), lines.map { it.y })
    }

    @Test
    fun theBordersNeverGoBackwards() {
        val line = pageLayout(listOf(glyph("a", 50.0), glyph("b", 20.0), glyph("c", 60.0))).single()
        assertTrue(line.edges.zipWithNext().all { (before, after) -> after >= before }, line.edges.toString())
    }
}
