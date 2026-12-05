/*
 * Filename: planning/CalendarMonthTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import kotlin.test.Test
import kotlin.test.assertEquals

class CalendarMonthTest {
    @Test
    fun aMonthStartsOnItsWeekdayAndHasItsDays() {
        val december = CalendarMonth.of("2026-12-18")
        assertEquals("dezembro de 2026", december.title)
        // The first of December of 2026 is a Tuesday.
        assertEquals(2 to 31, december.leading to december.days)
        assertEquals(29, CalendarMonth(2028, 2).days)
        assertEquals(28, CalendarMonth(2027, 2).days)
        assertEquals("2027-02-05", CalendarMonth(2027, 2).date(5))
    }

    @Test
    fun theMonthsGoAcrossTheYears() {
        assertEquals(CalendarMonth(2027, 1), CalendarMonth(2026, 12).next())
        assertEquals(CalendarMonth(2026, 12), CalendarMonth(2027, 1).previous())
        assertEquals(CalendarMonth(1970, 1), CalendarMonth.of(""))
    }
}
