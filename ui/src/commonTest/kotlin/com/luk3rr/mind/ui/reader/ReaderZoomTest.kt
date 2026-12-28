/*
 * Filename: ReaderZoomTest.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.reader

import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.ui.app.MAX_ZOOM
import com.luk3rr.mind.ui.app.MIN_ZOOM
import com.luk3rr.mind.ui.app.ZoomBounds
import com.luk3rr.mind.ui.app.fitWidthZoom
import com.luk3rr.mind.ui.app.measurableZoom
import com.luk3rr.mind.ui.app.zoomBounds
import com.luk3rr.mind.ui.app.zoomStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** An area pages are read in, in dp. */
private class Area(val width: Float, val height: Float, val density: Float)

private val PHONE = Area(384f, 700f, 2.8125f)
private val TABLET = Area(800f, 1100f, 2f)
private val DESKTOP = Area(1400f, 750f, 1f)
private val AREAS = listOf(PHONE, TABLET, DESKTOP)

private val A4 = PageSize(595.0, 842.0)
private val LARGE = PageSize(1600.0, 2133.0)
private val SMALL = PageSize(252.18, 331.254)
private val LANDSCAPE = PageSize(842.0, 595.0)
private val HUGE = PageSize(14_400.0, 14_400.0)
private val MIXED = listOf(A4, LARGE, SMALL, LANDSCAPE)

class ReaderZoomTest {
    private fun bounds(area: Area, vararg pages: PageSize) =
        zoomBounds(pages.toList(), area.width, area.height, area.density)

    private fun assertWholePageFits(bounds: ZoomBounds, page: PageSize, area: Area) {
        assertTrue(page.width * bounds.min < area.width, "$page is wider than the area at ${bounds.min}")
        assertTrue(page.height * bounds.min < area.height, "$page is taller than the area at ${bounds.min}")
    }

    @Test
    fun everyPageCanBeSeenWholeAndReadClosely() {
        for (area in AREAS) {
            for (page in listOf(A4, LARGE, SMALL, LANDSCAPE, HUGE)) {
                val bounds = bounds(area, page)
                assertWholePageFits(bounds, page, area)
                // Several times the width of the area, as far as the layout can measure.
                if (page != HUGE) {
                    assertTrue(bounds.max >= fitWidthZoom(page, area.width) * 3, "$page on ${area.width}: $bounds")
                }
                assertTrue(bounds.max > fitWidthZoom(page, area.width), "$page on ${area.width}: $bounds")
            }
        }
    }

    @Test
    fun anUnusualPageSizeIsNotBoundTighterThanANormalOne() {
        for (area in AREAS) {
            for (page in listOf(A4, LARGE, SMALL)) {
                val bounds = bounds(area, page)
                assertTrue(bounds.max >= fitWidthZoom(page, area.width) * 4, "$page on ${area.width}: $bounds")
                // Half of the whole page or less.
                assertTrue(page.width * bounds.min * 2 <= area.width, "$page on ${area.width}: $bounds")
                assertTrue(page.height * bounds.min * 2 <= area.height, "$page on ${area.width}: $bounds")
            }
        }
    }

    @Test
    fun mixedSizesOnlyWidenTheBounds() {
        for (area in AREAS) {
            val mixed = zoomBounds(MIXED, area.width, area.height, area.density)
            MIXED.forEach { page ->
                val alone = bounds(area, page)
                assertTrue(mixed.min <= alone.min, "$page on ${area.width}")
                assertWholePageFits(mixed, page, area)
                assertTrue(mixed.max >= fitWidthZoom(page, area.width) * 3, "$page on ${area.width}: $mixed")
            }
        }
    }

    @Test
    fun aGiantPageStaysMeasurableOnScreen() {
        for (area in AREAS) {
            for (pages in listOf(listOf(HUGE), listOf(HUGE, SMALL))) {
                val bounds = zoomBounds(pages, area.width, area.height, area.density)
                val shown = minOf(bounds.max, measurableZoom(HUGE, area.density))
                assertTrue(shown * HUGE.height * area.density <= 30_001, "$pages on ${area.width}: $bounds")
            }
        }
    }

    @Test
    fun theStepsAreQuartersInTheOrdinaryRangeAndProportionalOutsideIt() {
        assertEquals(1.25f, zoomStep(1f, closer = true))
        assertEquals(0.75f, zoomStep(1f, closer = false))
        assertEquals(MIN_ZOOM, zoomStep(0.6f, closer = false))
        assertEquals(MIN_ZOOM, zoomStep(0.45f, closer = true))
        assertEquals(0.2f, zoomStep(0.25f, closer = false))
        assertEquals(5f, zoomStep(4f, closer = true))
        assertEquals(MAX_ZOOM, zoomStep(3.5f, closer = false))
    }
}
