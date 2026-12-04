/*
 * Filename: PlanningScreensTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.PLAN_BAND_TAG
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class PlanningScreensTest {
    private fun core(planning: ScriptedPlanning) = ScriptedCore(ScriptedStudy(cards(1)), planning = planning)

    private fun subjects() = ScriptedPlanning("Álgebra" to null, "Biologia" to 5)

    @Test
    fun anEmptyPlanningHasNoBandAndTheFirstSubjectBringsIt() = runComposeUiTest {
        show(core(ScriptedPlanning()))
        goTo(Section.PLANO)
        waitForIdle()
        onNodeWithTag("plan-empty").assertIsDisplayed()
        onNodeWithTag(PLAN_BAND_TAG).assertDoesNotExist()

        onNodeWithTag("plan-first-subject").performClick()
        onNodeWithTag("subject-title").performTextInput("Álgebra")
        onNodeWithTag("subject-add").performClick()
        waitForIdle()
        onNodeWithTag("queue-close").performClick()
        waitForIdle()

        onNodeWithTag(PLAN_BAND_TAG).assertIsDisplayed()
        onNodeWithTag("band-s0").assertTextContains("● atual")
        onNodeWithTag("plan-empty").assertDoesNotExist()
    }

    @Test
    fun advancingMovesTheCurrentAndCanBeUndone() = runComposeUiTest {
        show(core(subjects()))
        goTo(Section.PLANO)
        waitForIdle()
        onNodeWithTag("band-s1").assertTextContains("visto há 5 dias")
        onNodeWithTag("plan-undo").assertDoesNotExist()

        onNodeWithTag("plan-advance").performClick()
        waitForIdle()
        onNodeWithTag("band-s1").assertTextContains("● atual")
        onNodeWithTag("band-s0").assertTextContains("visto hoje")
        onNodeWithText("Desfazer (Álgebra)").performClick()
        waitForIdle()

        onNodeWithTag("band-s0").assertTextContains("● atual")
        onNodeWithTag("band-s1").assertTextContains("visto há 5 dias")
        onNodeWithTag("plan-undo").assertDoesNotExist()
    }

    @Test
    fun theBandIsOnlyOnTheScreensOfThePlanning() = runComposeUiTest {
        show(core(subjects()))
        waitForIdle()
        onNodeWithTag(PLAN_BAND_TAG).assertDoesNotExist()
        goTo(Section.PLANO)
        waitForIdle()
        onNodeWithTag(PLAN_BAND_TAG).assertIsDisplayed()
        goTo(Section.CADERNO)
        waitForIdle()
        onNodeWithTag(PLAN_BAND_TAG).assertDoesNotExist()
    }

    @Test
    fun aRefusedActionSaysWhy() = runComposeUiTest {
        show(core(ScriptedPlanning("Álgebra" to null, failAdvance = true)))
        goTo(Section.PLANO)
        waitForIdle()
        onNodeWithTag("plan-advance").performClick()
        waitForIdle()
        onNodeWithTag("plan-problem").assertTextContains("Disco cheio.")

        onNodeWithTag("plan-new-subject").performClick()
        onNodeWithTag("subject-title").performTextInput("x".repeat(41))
        onNodeWithTag("subject-add").performClick()
        waitForIdle()
        onNodeWithTag("queue-problem").assertTextContains("Use um nome curto.")
    }

    @Test
    fun aPlanningThatCannotBeWrittenHasTheActionsOff() = runComposeUiTest {
        show(core(ScriptedPlanning("Álgebra" to null, writable = false)))
        goTo(Section.PLANO)
        waitForIdle()
        onNodeWithTag("plan-advance").assertIsNotEnabled()
        onNodeWithTag("plan-new-subject").assertIsNotEnabled()
        onNodeWithTag("plan-organize").assertIsNotEnabled()
    }

    @Test
    fun aPlanningThatCannotBeOpenedOffersToTryAgain() = runComposeUiTest {
        val planning = ScriptedPlanning("Álgebra" to null, failLoad = true)
        show(core(planning))
        goTo(Section.PLANO)
        waitForIdle()
        onNodeWithTag("plan-failed").assertIsDisplayed()

        planning.failLoad = false
        onNodeWithTag("plan-retry").performClick()
        waitForIdle()
        onNodeWithTag(PLAN_BAND_TAG).assertIsDisplayed()
    }
}
