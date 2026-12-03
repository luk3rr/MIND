/*
 * Filename: PracticeScreensTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.luk3rr.mind.core.contract.FeedbackMode
import com.luk3rr.mind.core.contract.PracticeSettingsInfo
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PracticeScreensTest {
    private fun core(
        practice: ScriptedPractice = ScriptedPractice(listOf(1, 2, 3)),
        pretest: ScriptedPretest = ScriptedPretest(),
        readOnly: Boolean = false,
        pending: Int = 0,
    ) = ScriptedCore(
        ScriptedStudy(cards(1), pending = pending),
        readOnly = readOnly,
        practice = practice,
        pretest = pretest,
    )

    @Test
    fun theMenuHasThePracticeSection() = runComposeUiTest {
        show(core())
        goTo(Section.PRATICAR)
        waitForIdle()
        onNodeWithTag("tab-PRATICAR").assertIsSelected()
    }

    @Test
    fun immediateFeedbackShowsTheCorrectionAndTheScoreOfTheDay() = runComposeUiTest {
        val practice = ScriptedPractice(listOf(1, 2, 3))
        show(core(practice))
        goTo(Section.PRATICAR)
        onNodeWithText("Questão 1 de 1", substring = true).assertIsDisplayed()
        onNodeWithTag("answer").assertIsNotEnabled()
        onNodeWithTag("option-A").performScrollTo().performClick()
        onNodeWithTag("answer").performScrollTo().assertIsEnabled().performClick()
        waitForIdle()
        onNodeWithTag("verdict").assertIsDisplayed()
        onNodeWithText("Resposta errada.").assertIsDisplayed()
        assertEquals(listOf(1), practice.answers.map { it.itemId })
        onNodeWithTag("next").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Questão 2 de 2", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun feedbackAtTheEndOfTheBlockWaitsAndComesWhenTheBlockIsReleased() = runComposeUiTest {
        val practice = ScriptedPractice(
            listOf(1, 2),
            PracticeSettingsInfo(FeedbackMode.BLOCK, confidence = false, interleave = false),
        )
        show(core(practice))
        goTo(Section.PRATICAR)
        onNodeWithTag("option-B").performClick()
        onNodeWithTag("answer").performClick()
        waitForIdle()
        onNodeWithText("Resposta registrada. O gabarito e o comentário aparecem ao fim do bloco.").assertIsDisplayed()
        onNodeWithTag("see-feedback").performClick()
        waitForIdle()
        onNodeWithTag("block-title").assertIsDisplayed()
        assertEquals(listOf(listOf(1)), practice.released)
        onNodeWithTag("new-block").performClick()
        waitForIdle()
        onNodeWithTag("position").assertIsDisplayed()
    }

    @Test
    fun theConfidenceIsAskedForWhenTheWorkspaceWantsIt() = runComposeUiTest {
        val practice = ScriptedPractice(
            listOf(1),
            PracticeSettingsInfo(FeedbackMode.IMMEDIATE, confidence = true, interleave = false),
        )
        show(core(practice))
        goTo(Section.PRATICAR)
        onNodeWithTag("option-B").performClick()
        onNodeWithTag("answer").performClick()
        waitForIdle()
        onNodeWithText("Informe o quanto você está seguro.").assertIsDisplayed()
        assertEquals(0, practice.answers.size)
        onNodeWithTag("confidence-3").performClick()
        onNodeWithTag("answer").performClick()
        waitForIdle()
        assertEquals(3, practice.answers.single().confidence)
    }

    @Test
    fun theSettingsDialogSavesTheModeAndRestoresTheDefaults() = runComposeUiTest {
        val practice = ScriptedPractice(listOf(1))
        show(core(practice))
        goTo(Section.PRATICAR)
        onNodeWithTag("practice-settings").performClick()
        onNodeWithTag("mode-BLOCK").performClick()
        onNodeWithTag("toggle-confidence").performClick()
        onNodeWithTag("practice-settings-save").performClick()
        waitForIdle()
        assertEquals(FeedbackMode.BLOCK, practice.settings.feedback)
        assertEquals(true, practice.settings.confidence)
        onNodeWithTag("practice-settings").performClick()
        onNodeWithText("Restaurar padrões").performClick()
        onNodeWithTag("practice-settings-save").performClick()
        waitForIdle()
        assertEquals(FeedbackMode.IMMEDIATE, practice.settings.feedback)
    }

    @Test
    fun skippingAndGoingBackKeepsWhatWasAnswered() = runComposeUiTest {
        val practice = ScriptedPractice(listOf(1, 2))
        show(core(practice))
        goTo(Section.PRATICAR)
        onNodeWithTag("skip").performClick()
        waitForIdle()
        onNodeWithText("Questão 2 de 2", substring = true).assertIsDisplayed()
        onNodeWithTag("previous").performClick()
        onNodeWithText("Questão 1 de 2", substring = true).assertIsDisplayed()
        onNodeWithTag("skip").performClick()
        waitForIdle()
        onNodeWithTag("skip").performClick()
        waitForIdle()
        onNodeWithTag("practice-empty").assertIsDisplayed()
        onNodeWithTag("back-to-skipped").performClick()
        onNodeWithText("Questão 1 de 2", substring = true).assertIsDisplayed()
    }

    @Test
    fun aQueueWithNoQuestionSaysSo() = runComposeUiTest {
        show(core(ScriptedPractice(emptyList())))
        goTo(Section.PRATICAR)
        onNodeWithText("Nenhuma questão para praticar agora.").assertIsDisplayed()
    }

    @Test
    fun aFailureWhileSavingShowsTheReasonAndKeepsTheQuestion() = runComposeUiTest {
        val practice = ScriptedPractice(listOf(1)).also { it.failAnswer = true }
        show(core(practice))
        goTo(Section.PRATICAR)
        onNodeWithTag("option-A").performClick()
        onNodeWithTag("answer").performClick()
        waitForIdle()
        onNodeWithText("Disco cheio.").assertIsDisplayed()
        onNodeWithTag("answer").assertIsEnabled()
    }
}
