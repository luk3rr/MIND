/*
 * Filename: PlanningScreensTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.app.PLAN_BAND_TAG
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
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

    private fun ComposeUiTest.openPlan(planning: ScriptedPlanning, width: Int = 1000) {
        show(core(planning), width = width)
        goTo(Section.PLANO)
        waitForIdle()
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    @Test
    fun enterAddsASubjectAndSavesAName() = runComposeUiTest {
        val planning = subjects()
        openPlan(planning)
        press("plan-organize")
        onNodeWithTag("subject-title").performTextInput("Cálculo")
        onNodeWithTag("subject-title").performKeyInput { pressKey(Key.Enter) }
        onNodeWithTag("queue-name-s0").performTextReplacement("Álgebra linear")
        onNodeWithTag("queue-name-s0").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()

        onNodeWithTag("open-board-s2").assertTextContains("Cálculo", substring = true)
        onNodeWithTag("open-board-s0").assertTextContains("Álgebra linear", substring = true)
        onNodeWithTag("queue-dialog").assertIsDisplayed()
    }

    @Test
    fun theQueueIsOrderedRenamedAndDeletedWithConfirmation() = runComposeUiTest {
        openPlan(subjects())
        press("plan-organize")

        press("queue-up-s1")
        onNodeWithTag("open-board-s1").assertTextContains("1.\u00A0Biologia")
        onNodeWithTag("queue-name-s1").performTextReplacement("Citologia")
        press("queue-close")
        onNodeWithTag("open-board-s1").assertTextContains("1.\u00A0Citologia")

        press("plan-organize")
        press("queue-delete-s0")
        onNodeWithTag("delete-text").assertTextContains("As raias dele serão apagadas.", substring = true)
        press("delete-cancel")
        onNodeWithTag("band-s0").assertExists()
        press("queue-delete-s0")
        press("delete-confirm")
        onNodeWithTag("band-s0").assertDoesNotExist()
    }

    @Test
    fun escClosesTheQueueAndItsQuestion() = runComposeUiTest {
        openPlan(subjects())
        press("plan-organize")
        press("queue-delete-s0")
        escCloses("delete-confirm")
        escCloses("queue-close")
        onNodeWithTag("band-s0").assertExists()
    }

    @Test
    fun aNameThatIsRefusedKeepsTheDialogOpen() = runComposeUiTest {
        openPlan(subjects())
        press("plan-organize")
        onNodeWithTag("queue-name-s0").performTextReplacement(" ")
        press("queue-close")

        onNodeWithTag("queue-problem").assertTextContains("Dê um nome ao assunto.")
        onNodeWithTag("queue-dialog").assertExists()
    }

    @Test
    fun aSubjectIsConcludedOnItsBoardAndReturnedFromTheCycle() = runComposeUiTest {
        openPlan(subjects())
        press("band-s0")
        onNodeWithTag(SCREEN_TITLE_TAG).assertTextContains("Álgebra")
        press("board-complete")

        onNodeWithTag("plan-concluded").assertIsDisplayed()
        onNodeWithTag("band-s1").assertTextContains("● atual")
        press("open-board-s1")
        press("board-complete")
        onNodeWithTag("plan-finished").assertIsDisplayed()
        onNodeWithText("A fila acabou: todos os assuntos foram concluídos.").assertIsDisplayed()

        press("return-s0")
        onNodeWithTag("band-s0").assertTextContains("● atual")
    }

    @Test
    fun theBoardMakesASubjectTheCurrentAndLeadsToItsWorkspace() = runComposeUiTest {
        val planning = subjects()
        openPlan(planning)
        press("plan-organize")
        onNodeWithTag("board-open-workspace").assertDoesNotExist()
        press("queue-workspace-s1")
        press("queue-workspace-s1-1")
        press("queue-close")

        press("band-s1")
        press("board-study-now")
        onNodeWithTag("band-s1").assertTextContains("● atual")
        onNodeWithTag("board-study-now").assertDoesNotExist()
        press("board-open-workspace")

        onNodeWithTag(PLAN_BAND_TAG).assertDoesNotExist()
        assertEquals(listOf<Pair<String, Int?>>("s1" to 1), planning.linked)
    }

    @Test
    fun theMenuClosesTheBoard() = runComposeUiTest {
        openPlan(subjects())
        press("band-s0")
        press("menu-PLANO")
        onNodeWithTag("board-s0").assertDoesNotExist()
        press("band-s0")
        press("board-back")
        onNodeWithTag("board-s0").assertDoesNotExist()
    }

    @Test
    fun theBandFoldsIntoOneLine() = runComposeUiTest {
        val planning = subjects()
        openPlan(planning, width = 600)

        press("plan-fold")

        onNodeWithTag("band-s1").assertDoesNotExist()
        onNodeWithText("· depois: Biologia").assertIsDisplayed()
        onNodeWithTag("plan-advance").assertIsDisplayed()
        assertEquals(true, planning.folded)
        press("plan-fold")
        onNodeWithTag("band-s1").assertIsDisplayed()
    }

    @Test
    fun onAPhoneTheFoldedBandIsOneLineNoTallerThanAFingerWhateverTheNames() = runComposeUiTest {
        val long = "Genética e hereditariedade mendeliana dos organismos diploides"
        openPlan(ScriptedPlanning(long to null, "$long dois" to null), width = 384)
        press("plan-advance")

        press("plan-fold")

        val band = onNodeWithTag(PLAN_BAND_TAG).getUnclippedBoundsInRoot()
        assertTrue(band.bottom - band.top <= 48.dp, "the folded band is ${band.bottom - band.top} tall")
        onNodeWithText("depois:", substring = true).assertDoesNotExist()
        onNodeWithTag("plan-advance").assertIsDisplayed()
        onNodeWithTag("plan-undo").assertIsDisplayed().assertTextContains("Desfazer")
        onNodeWithTag("plan-fold").assertIsDisplayed()
    }

    @Test
    fun newSubjectOpensTheQueueWithTheCursorInItsFieldAndOrganizingDoesNot() = runComposeUiTest {
        openPlan(subjects())

        press("plan-organize")
        onNodeWithTag("subject-title").assertIsNotFocused()
        press("queue-close")
        press("plan-new-subject")

        onNodeWithTag("subject-title").assertIsFocused().assertIsDisplayed()
    }
}
