/*
 * Filename: StudyControlsTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.Piece
import com.luk3rr.mind.ui.app.STUDY_SCREEN_TAG
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val PHONE_WIDTH = 390
private const val PHONE_HEIGHT = 780

/** The study screens on a phone: folded controls, answers in sight and the next one brought into view. */
@OptIn(ExperimentalTestApi::class)
class StudyControlsTest {
    private fun onPhone(test: ComposeUiTest.() -> Unit) =
        runSkikoComposeUiTest(Size(PHONE_WIDTH.toFloat(), PHONE_HEIGHT.toFloat())) { test() }

    private fun ComposeUiTest.open(core: ScriptedCore, section: Section, memory: Prefs, width: Int = PHONE_WIDTH) {
        show(core, width = width, keyboardHints = false, memory = memory)
        goTo(section)
        waitForIdle()
    }

    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test
    fun aPhoneStartsWithTheControlsFoldedAndRemembersTheChoice() = onPhone {
        val memory = Prefs()
        open(ScriptedCore(ScriptedStudy(cards(1))), Section.ESTUDAR, memory)
        assertEquals(0, count("filter-topic"))
        onNodeWithTag("study-summary").assertIsDisplayed()

        onNodeWithTag("study-controls").performClick()
        waitForIdle()

        onNodeWithTag("filter-topic").assertIsDisplayed()
        assertEquals("open", memory.chosen["study-controls"])
    }

    @Test
    fun aWideWindowStartsWithTheControlsOpen() = runTallUiTest {
        open(ScriptedCore(ScriptedStudy(cards(1))), Section.ESTUDAR, Prefs(), width = 1000)
        onNodeWithTag("filter-topic").assertIsDisplayed()
    }

    @Test
    fun theAnswerAndItsRatingsStayInSightUnderALongCard() = onPhone {
        val long = List(80) { "Linha $it da resposta." }.joinToString("\n\n")
        val card = cardOf(1).copy(front = listOf(Piece(long, false)), back = listOf(Piece(long, false)))
        open(ScriptedCore(ScriptedStudy(listOf(card))), Section.ESTUDAR, Prefs())
        onNodeWithTag("reveal").assertIsDisplayed().performClick()
        waitForIdle()
        onNodeWithTag("rate-3").assertIsDisplayed()
    }

    @Test
    fun theNextCardIsShownFromItsStartAfterScrollingPastIt() = onPhone {
        val long = List(80) { "Linha $it." }.joinToString("\n\n")
        val both = cards(1, 2).map { it.copy(front = listOf(Piece(long, false)), back = listOf(Piece(long, false))) }
        open(ScriptedCore(ScriptedStudy(both)), Section.ESTUDAR, Prefs())
        onNodeWithTag("reveal").performClick()
        waitForIdle()
        onNodeWithTag("undo").performScrollTo()
        onNodeWithTag("rate-3").performClick()
        waitForIdle()
        val screen = onNodeWithTag(STUDY_SCREEN_TAG).getUnclippedBoundsInRoot()
        val card = onNodeWithTag("study-card").getUnclippedBoundsInRoot()
        assertTrue(card.top >= screen.top - 1.dp && card.top <= screen.top + 1.dp, "card ${card.top}, ${screen.top}")
    }
}
