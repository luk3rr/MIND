/*
 * Filename: ShellExtrasTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.ui.app.MaterialOrder
import com.luk3rr.mind.ui.app.QuickSwitch
import com.luk3rr.mind.ui.app.STATUS_BAR_TAG
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ShellExtrasTest {
    @Test
    fun aRunningStopwatchStaysInSightOnTheOtherScreens() = runComposeUiTest {
        val time = ScriptedTime().also { it.status = TimeStatus.RUNNING }
        show(ScriptedCore(ScriptedStudy(cards(1)), time))
        goTo(Section.PRATICAR)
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
    fun theStatusBarTellsTheVersionAndSwitchesTheThemeAndTheSection() = runComposeUiTest {
        val switch = QuickSwitch()
        show(ScriptedCore(ScriptedStudy(cards(1))), quickSwitch = switch)
        onNodeWithTag(STATUS_BAR_TAG).assertIsDisplayed()
        onNodeWithContentDescription("Tema escuro").assertIsDisplayed()
        onNodeWithTag("bar-theme").performClick()
        waitForIdle()
        onNodeWithContentDescription("Tema claro").assertIsDisplayed()
        onNodeWithTag("bar-switch").performClick()
        waitForIdle()
        onNodeWithTag("switch-query").assertIsDisplayed()
    }

    @Test
    fun aNarrowWindowHasNoStatusBar() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(1))), width = 600)
        onNodeWithTag(STATUS_BAR_TAG).assertDoesNotExist()
        onNodeWithTag("back-to-workspaces").assertIsDisplayed()
    }

    @Test
    fun theOrderOfTheMaterialsGoesFromRecentToTheNames() {
        assertEquals(
            listOf("Mais recentes", "Nome (A a Z)", "Nome (Z a A)"),
            MaterialOrder.entries.map { it.label },
        )
    }
}
