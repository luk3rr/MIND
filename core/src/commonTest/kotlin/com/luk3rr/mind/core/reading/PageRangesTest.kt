/*
 * Filename: PageRangesTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reading

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PageRangesTest {
    @Test
    fun aStepForwardReadsThePagesLeftBehind() {
        assertEquals(10..10, pagesRead(10, 11, 100))
        assertEquals(10..14, pagesRead(10, 15, 100))
    }

    @Test
    fun goingBackStayingAndJumpingReadNothing() {
        assertNull(pagesRead(10, 10, 100))
        assertNull(pagesRead(10, 9, 100))
        assertNull(pagesRead(10, 16, 100))
        assertNull(pagesRead(null, 3, 100))
    }

    @Test
    fun reachingTheEndReadsTheLastPage() {
        assertEquals(98..100, pagesRead(98, 100, 100))
        assertEquals(99..99, pagesRead(99, 100, null))
    }

    @Test
    fun aPageCountsOnceAndTheTextRoundTrips() {
        val pages = PageRanges.NONE + (10..12) + (11..11) + (13..14) + (20..20)
        assertEquals("10-14,20", pages.toString())
        assertEquals(6, pages.count)
        assertEquals(10, pages.first)
        assertEquals(20, pages.last)
        assertEquals("10-14,20", PageRanges.parse(pages.toString()).toString())
    }

    @Test
    fun textThatIsNotARangeIsLeftOut() {
        assertEquals("3", PageRanges.parse("x,3,9-4,0,1-2-3").toString())
        assertEquals(0, PageRanges.parse("").count)
    }
}
