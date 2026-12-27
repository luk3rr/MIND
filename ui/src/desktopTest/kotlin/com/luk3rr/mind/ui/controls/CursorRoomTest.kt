/*
 * Filename: CursorRoomTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals

/** A tablet on its side with the keyboard up: what is left ends at 816 of the 1600 of the screen. */
private val ABOVE_KEYBOARD = IntRect(0, 0, 2560, 816)
private val LIST = IntSize(880, 270)

private fun cursor(x: Int, y: Int) = IntRect(x, y, x + 2, y + 40)

class CursorRoomTest {
    private fun place(cursor: IntRect, popup: IntSize = LIST, area: IntRect = ABOVE_KEYBOARD) =
        CursorRoom(cursor, area).place(popup)

    @Test
    fun goesUnderTheCursorWhenItFitsThere() {
        assertEquals(IntOffset(500, 240), place(cursor(500, 200)))
    }

    @Test
    fun goesOverTheCursorWhenTheKeyboardLeavesNoRoomUnderIt() {
        assertEquals(IntOffset(500, 380), place(cursor(500, 650)))
    }

    @Test
    fun isNoTallerThanTheSideWithMoreRoom() {
        val room = CursorRoom(cursor(500, 200), IntRect(0, 0, 2560, 360))

        assertEquals(200, room.height)
        assertEquals(IntOffset(500, 0), room.place(IntSize(880, 200)))
    }

    @Test
    fun aCursorBehindTheKeyboardCountsAsOnItsEdge() {
        assertEquals(IntOffset(500, 546), place(cursor(500, 1200)))
        assertEquals(816, CursorRoom(cursor(500, 1200), ABOVE_KEYBOARD).height)
    }

    @Test
    fun staysInsideTheAreaAtItsSides() {
        assertEquals(IntOffset(1680, 240), place(cursor(2400, 200)))
        assertEquals(IntOffset(100, 240), place(cursor(20, 200), area = IntRect(100, 0, 2560, 816)))
    }

    @Test
    fun keepsOffTheBarAtTheTop() {
        assertEquals(IntOffset(500, 48), place(cursor(500, 500), IntSize(880, 700), IntRect(0, 48, 2560, 816)))
    }
}
