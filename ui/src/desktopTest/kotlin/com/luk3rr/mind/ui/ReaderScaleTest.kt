/*
 * Filename: ReaderScaleTest.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.ui.app.NovoItemModel
import com.luk3rr.mind.ui.app.ReaderModel
import com.luk3rr.mind.ui.app.ReaderScreen
import com.luk3rr.mind.ui.app.ReaderTarget
import com.luk3rr.mind.ui.app.ZoomBounds
import com.luk3rr.mind.ui.app.drawScale
import com.luk3rr.mind.ui.app.fitWidthZoom
import com.luk3rr.mind.ui.app.zoomBounds
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class Screen(val width: Float, val height: Float, val density: Float)

private val SCREENS = listOf(Screen(384f, 700f, 2.8125f), Screen(800f, 1100f, 2f), Screen(1400f, 750f, 1f))

private val SHEETS = listOf(
    PageSize(595.0, 842.0),
    PageSize(1600.0, 2133.0),
    PageSize(252.18, 331.254),
    PageSize(14_400.0, 14_400.0),
)

/** Every scale the reader screen can ask for is one the core draws. */
@OptIn(ExperimentalTestApi::class)
class ReaderScaleTest {
    private val reader = ScriptedReader()
    private val core = ScriptedCore(ScriptedStudy(emptyList()), reader = reader)

    @Test
    fun aPageThatCannotBeDrawnIsAMessageAndTheReaderGoesOn() = runTest {
        val model = ReaderModel(core, 1, ReaderTarget(1))
        model.load()
        for (failure in listOf(IllegalStateException("quebrado"), OutOfMemoryError())) {
            reader.drawError = failure
            assertNull(model.image(1, 1.0))
            assertTrue(assertNotNull(model.error).startsWith("Não foi possível desenhar a página 1"), model.error)
        }
        reader.drawError = null
        assertNotNull(model.image(1, 1.0))
        assertNull(model.error)
    }

    @Test
    fun aSavedZoomOutsideTheBoundsIsBroughtInsideAndThePageStays() = runTest {
        val bounds = ZoomBounds(0.25f, 9f)
        for ((saved, opened) in listOf(500f to 9f, 0.001f to 0.25f, 4f to 4f)) {
            reader.lastPage = 2
            val model = ReaderModel(core, 1, ReaderTarget(1), leftZoom = saved)
            model.load()
            model.boundTo(bounds)
            assertEquals(opened, model.zoom, "saved $saved")
            assertEquals(2, model.page)
        }
    }

    @Test
    fun aZoomChosenNowIsNotTouchedByLaterBounds() = runTest {
        val model = ReaderModel(core, 1, ReaderTarget(1), leftZoom = 2f)
        model.load()
        model.boundTo(ZoomBounds(0.25f, 9f))
        model.zoomTo(8f)
        model.boundTo(ZoomBounds(0.25f, 3f))
        assertEquals(8f, model.zoom)
    }

    @Test
    fun aPdfLeftAtAZoomTooLargeOpensAndShowsItsPages() = runComposeUiTest {
        reader.pageSize = PageSize(252.18, 331.254)
        val model = ReaderModel(core, 1, ReaderTarget(1), leftZoom = 500f)
        setContent { ReaderScreen(model, NovoItemModel(core, 1), canWrite = false, keyboardHints = false) }
        waitForIdle()
        onNodeWithTag("reader-image-1").assertExists()
        assertTrue(assertNotNull(model.zoom) < 500f)
    }

    @Test
    fun aFailureToDrawIsShownOnTheScreenOfTheReader() = runComposeUiTest {
        reader.drawError = IllegalArgumentException("scale out of range")
        val model = ReaderModel(core, 1, ReaderTarget(1))
        setContent { ReaderScreen(model, NovoItemModel(core, 1), canWrite = false, keyboardHints = false) }
        waitForIdle()
        onNodeWithText("Não foi possível desenhar a página", substring = true).assertExists()
    }

    @Test
    fun everyZoomTheReaderOffersCanBeDrawn() = runTest {
        for (screen in SCREENS) {
            for (sheet in SHEETS) {
                reader.pageSize = sheet
                val model = ReaderModel(core, 1, ReaderTarget(1))
                model.load()
                val bounds = zoomBounds(listOf(sheet), screen.width, screen.height, screen.density)
                for (zoom in listOf(bounds.min, fitWidthZoom(sheet, screen.width), bounds.max)) {
                    assertNotNull(model.image(1, drawScale(sheet, zoom, screen.density)), "$sheet at $zoom")
                }
            }
        }
    }
}
