/*
 * Filename: ShellExtrasTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.ui.app.MaterialOrder
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ShellExtrasTest {
    @Test
    fun aRunningStopwatchStaysInSightOnTheOtherScreens() = runComposeUiTest {
        val time = ScriptedTime().also { it.status = TimeStatus.RUNNING }
        show(ScriptedCore(ScriptedStudy(cards(1)), time))
        onNodeWithText("Praticar").performClick()
        waitForIdle()
        onNodeWithTag("timer-strip").assertIsDisplayed()
        onNodeWithTag("strip-toggle").performClick()
        waitForIdle()
        onNodeWithTag("strip-stop").performClick()
        waitForIdle()
        assertEquals(listOf("pause", "stop"), time.calls)
        onNodeWithTag("timer-strip").assertDoesNotExist()
    }

    @Test
    fun theOrderOfTheMaterialsGoesFromRecentToTheNames() {
        assertEquals(
            listOf("mais recentes", "nome (A a Z)", "nome (Z a A)"),
            MaterialOrder.entries.map { it.label },
        )
    }
}
