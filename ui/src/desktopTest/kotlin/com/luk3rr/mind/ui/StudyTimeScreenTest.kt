/*
 * Filename: StudyTimeScreenTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Longer than the reader takes to tell the timer again. */
private const val BETWEEN_SIGNS_MS = 5_100L

/** What the screens tell the study timer, and what they say of it. */
@OptIn(ExperimentalTestApi::class)
class StudyTimeScreenTest {
    private val time = ScriptedTime()
    private val library = library().apply { materials[1] = materials[1].copy(kind = "md") }
    private val material = library.materials[0].id

    private fun ComposeUiTest.openLibrary() {
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library, reader = ScriptedReader(), time = time))
        goTo(Section.BIBLIOTECA)
        waitForIdle()
    }

    private fun ComposeUiTest.read() {
        openLibrary()
        onNodeWithTag("open-material-$material").performScrollTo().performClick()
        waitForIdle()
    }

    /** The signs that [act] made the reader send, once it may send again. */
    private fun ComposeUiTest.signsOf(act: ComposeUiTest.() -> Unit): Int {
        // The clock the reader throttles by is the real one.
        Thread.sleep(BETWEEN_SIGNS_MS)
        val before = time.readings.size
        act()
        waitForIdle()
        return time.readings.size - before
    }

    @Test
    fun scrollingTouchingAndTypingOnAPageCountAsReading() = runComposeUiTest {
        read()
        assertTrue(time.readings.isNotEmpty() && time.readings.all { it == material }, "opening counts")
        assertTrue(signsOf { onNodeWithTag("reader").performMouseInput { scroll(1f) } } > 0, "the wheel")
        assertTrue(signsOf { onNodeWithTag("reader").performTouchInput { swipeUp() } } > 0, "a finger")
        assertTrue(signsOf { onNodeWithTag("reader").performKeyInput { pressKey(Key.J) } } > 0, "a key")
    }

    @Test
    fun leavingTheReaderIsTold() = runComposeUiTest {
        read()
        assertTrue(time.left.isEmpty())
        onNodeWithTag("reader-back").performClick()
        waitForIdle()
        val left = time.left.single()
        assertEquals(ActivitySource.READING to material, left.source to left.materialId)
    }

    @Test
    fun readingTheTextOfAMaterialCounts() = runComposeUiTest {
        openLibrary()
        val text = library.materials[1].id
        onNodeWithTag("open-material-$text").performScrollTo().performClick()
        waitForIdle()
        assertTrue(text in time.readings)
    }

    @Test
    fun theTimeThatWasNotCountedIsOfferedAndAnswered() = runComposeUiTest {
        time.missed = 900
        read()
        mainClock.advanceTimeBy(1_100)
        waitForIdle()
        onNodeWithTag("missed-time").assertIsDisplayed()
        onNodeWithTag("missed-time-count").performClick()
        waitForIdle()
        assertTrue("acceptMissed" in time.calls)
        mainClock.advanceTimeBy(1_100)
        waitForIdle()
        assertEquals(0, onAllNodesWithTag("missed-time").fetchSemanticsNodes().size)
        time.missed = 900
        mainClock.advanceTimeBy(1_100)
        waitForIdle()
        onNodeWithTag("missed-time-drop").performClick()
        waitForIdle()
        assertTrue("dismissMissed" in time.calls)
    }
}
