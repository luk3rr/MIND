/*
 * Filename: ReaderTimesTest.kt
 * Created on: January 2, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.PausedReason
import com.luk3rr.mind.core.contract.TimeMode
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SHORT = "Apostila"
private val LONG = "A very long fictitious title of a study document ".repeat(4).trim()
private const val DESKTOP = 1000
private const val TABLET = 800
private const val PHONE = 380

/** The two times of the reader, and the name of the document over the pages of the reading mode. */
@Suppress("TooManyFunctions") // one test for each width and length of name, with the steps they share
@OptIn(ExperimentalTestApi::class)
class ReaderTimesTest {
    private val time = ScriptedTime().apply {
        status = TimeStatus.RUNNING
        mode = TimeMode.AUTO
        readingToday = 3_910
        documentToday = 760
    }
    private val reader = ScriptedReader()

    private fun ComposeUiTest.open(width: Int, title: String = SHORT) {
        reader.title = title
        show(
            ScriptedCore(ScriptedStudy(cards(1)), library = library(), reader = reader, time = time),
            width = width,
            keyboardHints = width == DESKTOP,
        )
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("open-material-1").performScrollTo().performClick()
        waitForIdle()
        tick()
    }

    private fun ComposeUiTest.tick() {
        mainClock.advanceTimeBy(1_100)
        waitForIdle()
    }

    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun ComposeUiTest.enterReading() {
        onNodeWithTag("reading-enter").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.tapOnPage() {
        onNodeWithTag("reader-area").performTouchInput { click(center) }
        waitForIdle()
    }

    private fun ComposeUiTest.assertTimesFit(width: Int) {
        onNodeWithTag("time-today").assertIsDisplayed().assertTextEquals("Leitura hoje 1:05:10")
        onNodeWithTag("time-document").assertIsDisplayed().assertTextEquals("Neste documento 12:40")
        val today = onNodeWithTag("time-today").getUnclippedBoundsInRoot()
        val document = onNodeWithTag("time-document").getUnclippedBoundsInRoot()
        assertEquals(today.top, document.top, "side by side at $width")
        assertTrue(today.right < document.left, "one after the other at $width: $today $document")
        assertTrue(today.left >= 0.dp && document.right <= width.dp, "inside at $width: $today $document")
    }

    private fun footer(width: Int) = runComposeUiTest {
        open(width)
        assertTimesFit(width)
        assertTrue(time.asked.all { it.materialId == 1 }, "${time.asked}")
    }

    private fun menu(width: Int, title: String) = runComposeUiTest {
        open(width, title)
        enterReading()
        // The menu is hidden: nothing of it is over the pages.
        listOf("time-label", "reading-title").forEach { assertEquals(0, count(it), it) }
        tapOnPage()
        tick()
        assertTimesFit(width)
        onNodeWithTag("reading-title").assertIsDisplayed().assertTextEquals(title)
        val name = onNodeWithTag("reading-title").getUnclippedBoundsInRoot()
        assertTrue(name.left >= 0.dp && name.right <= width.dp, "inside at $width: $name")
        assertTrue(name.bottom - name.top < 40.dp, "one line at $width: $name")
        mainClock.advanceTimeBy(500)
        tapOnPage()
        listOf("time-label", "reading-title").forEach { assertEquals(0, count(it), it) }
    }

    @Test
    fun theTimesSitSideBySideOnADesktop() = footer(DESKTOP)

    @Test
    fun theTimesSitSideBySideOnATablet() = footer(TABLET)

    @Test
    fun theTimesSitSideBySideOnAPhone() = footer(PHONE)

    @Test
    fun theMenuShowsNameAndTimesOnADesktop() = menu(DESKTOP, SHORT)

    @Test
    fun theMenuShowsNameAndTimesOnATablet() = menu(TABLET, SHORT)

    @Test
    fun theMenuShowsNameAndTimesOnAPhone() = menu(PHONE, SHORT)

    @Test
    fun aLongNameStaysOnOneLineOnADesktop() = menu(DESKTOP, LONG)

    @Test
    fun aLongNameStaysOnOneLineOnATablet() = menu(TABLET, LONG)

    @Test
    fun aLongNameStaysOnOneLineOnAPhone() = menu(PHONE, LONG)

    @Test
    fun aCutNameIsShownWholeUnderThePointerAndUnderALongTouch() = runComposeUiTest {
        open(PHONE, LONG)
        enterReading()
        tapOnPage()
        onNodeWithTag("reading-title").performTouchInput { longClick() }
        waitForIdle()
        assertEquals(1, count("name-tip"))
        mainClock.advanceTimeBy(5_000)
        waitForIdle()
        assertEquals(0, count("name-tip"))
        onNodeWithTag("reading-title").performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(1_500)
        waitForIdle()
        assertEquals(1, count("name-tip"))
    }

    @Test
    fun theNumbersFollowTheTimerAndSayWhyTheyStandStill() = runComposeUiTest {
        open(DESKTOP)
        assertEquals(0, count("time-status"))
        time.status = TimeStatus.PAUSED
        time.reason = PausedReason.IDLE
        tick()
        onNodeWithTag("time-status").assertTextEquals("Pausado: sem atividade")
        onNodeWithTag("time-today").assertIsDisplayed()
        time.status = TimeStatus.RUNNING
        time.mode = TimeMode.MANUAL
        time.readingToday = 3_920
        tick()
        onNodeWithTag("time-status").assertTextEquals("Cronômetro manual ligado")
        onNodeWithTag("time-today").assertTextEquals("Leitura hoje 1:05:20")
    }

    @Test
    fun nothingIsShownWhereNothingWasCounted() = runComposeUiTest {
        time.status = TimeStatus.IDLE
        time.readingToday = 0
        open(DESKTOP)
        assertEquals(0, count("time-label"))
    }
}
