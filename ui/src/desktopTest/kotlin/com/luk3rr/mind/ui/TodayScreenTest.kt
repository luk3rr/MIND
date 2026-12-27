/*
 * Filename: TodayScreenTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val PHONE_WIDTH = 360

@OptIn(ExperimentalTestApi::class)
class TodayScreenTest {
    @Test
    fun theStopwatchIsStartedFromToday() = runComposeUiTest {
        val time = ScriptedTime()
        show(ScriptedCore(ScriptedStudy(cards(1)), time))
        onNodeWithTag("timer-start").performScrollTo().performClick()
        waitForIdle()
        assertEquals(listOf("start"), time.calls)
        onNodeWithTag("timer-pause").assertIsDisplayed()
    }

    @Test
    fun theQuestionsWaitingLeadToThePractice() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(1)), practice = ScriptedPractice(listOf(1, 2))))
        onNodeWithTag("today-practice").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Pergunta 1?").assertIsDisplayed()
    }

    @Test
    fun theTopicsThatNeedWorkAreShownOnTodayToo() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(1))))
        onNodeWithText("Tópicos para reforçar").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theAccuracyOfAWeakTopicIsOneLineOnAPhone() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(1))), width = PHONE_WIDTH)
        onNodeWithTag("weak-train-1").performScrollTo()
        val label = onNodeWithText("Acerto", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val rate = onNode(hasText("%", substring = true), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(abs(label.center.y - rate.center.y) <= 2f, "the label and the rate are on different lines")
        assertTrue(rate.left - label.right > PHONE_WIDTH / 3, "the bar does not take the width of the row")
    }
}
