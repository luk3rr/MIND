/*
 * Filename: TodayScreenTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
