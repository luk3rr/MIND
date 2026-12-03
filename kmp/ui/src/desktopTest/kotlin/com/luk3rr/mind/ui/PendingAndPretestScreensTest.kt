/*
 * Filename: PendingAndPretestScreensTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PendingAndPretestScreensTest {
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
    fun theTodayScreenOffersThePendingFeedbackAndTheScreenOpensIt() = runComposeUiTest {
        val practice = ScriptedPractice(listOf(1))
        practice.pendingToOpen = mutableListOf(
            com.luk3rr.mind.core.contract.Feedback(
                7, 1, "Pergunta 1?", true, "B", "B", "Porque sim.",
                listOf(com.luk3rr.mind.core.contract.FeedbackOption("B", "Alternativa B", "Sim.")),
                null, "2026-03-10T15:00:00.000Z", "Notas", 3, "Trecho.",
            ),
        )
        show(core(practice, pending = 1))
        onNodeWithTag("pending-banner").assertIsDisplayed()
        onNodeWithTag("pending-open").performClick()
        waitForIdle()
        onNodeWithTag("pending-count").assertIsDisplayed()
        onNodeWithTag("open-feedback").performClick()
        waitForIdle()
        onNodeWithText("Respostas liberadas").assertIsDisplayed()
        onNodeWithText("Resposta correta!").assertIsDisplayed()
        onNodeWithTag("pending-back").performClick()
        onNodeWithTag("practice-counts").assertIsDisplayed()
    }

    @Test
    fun theEmptyPendingScreenSaysThereIsNothing() = runComposeUiTest {
        show(core())
        onNodeWithText("Praticar").performClick()
        onNodeWithTag("open-pending").performClick()
        waitForIdle()
        onNodeWithTag("pending-empty").assertIsDisplayed()
    }

    @Test
    fun thePretestStartsFromAMaterialAnswersAndShowsTheScoreAndTheHistory() = runComposeUiTest {
        val pretest = ScriptedPretest()
        show(core(pretest = pretest))
        onNodeWithText("Estatísticas").performClick()
        waitForIdle()
        onNodeWithTag("pretest-1").performScrollTo().performClick()
        onNodeWithText("Pré-teste: Notas de aula").assertIsDisplayed()
        onNodeWithTag("pretest-count").performTextReplacement("2")
        onNodeWithTag("pretest-start").performClick()
        waitForIdle()
        onNodeWithText("Esta rodada não conta nas estatísticas", substring = true).assertIsDisplayed()
        onNodeWithTag("option-B").performClick()
        onNodeWithTag("answer").performClick()
        waitForIdle()
        onNodeWithTag("option-A").performClick()
        onNodeWithTag("answer").performClick()
        waitForIdle()
        onNodeWithTag("score").assertIsDisplayed()
        onNodeWithText("1 de 2 certas").assertIsDisplayed()
        assertEquals(listOf("B", "A"), pretest.answers.map { it.answer })
        onNodeWithTag("pretest-again").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("pretest-history").performClick()
        waitForIdle()
        onNodeWithTag("history-empty").assertIsDisplayed()
    }

    @Test
    fun aMaterialWithoutQuestionsExplainsWhyThereIsNoPretest() = runComposeUiTest {
        val pretest = ScriptedPretest().also { it.none = true }
        show(core(pretest = pretest))
        onNodeWithText("Estatísticas").performClick()
        waitForIdle()
        onNodeWithTag("pretest-1").performScrollTo().performClick()
        onNodeWithTag("pretest-start").performClick()
        waitForIdle()
        onNodeWithText("Gere e aprove questões deste material primeiro.").assertIsDisplayed()
        onNodeWithTag("pretest-back").performClick()
        waitForIdle()
        onNodeWithTag("pretest-1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun choosingASectionInTheMenuLeavesThePendingScreen() = runComposeUiTest {
        show(core())
        onNodeWithText("Praticar").performClick()
        onNodeWithTag("open-pending").performClick()
        waitForIdle()
        onNodeWithTag("pending-empty").assertIsDisplayed()
        onNodeWithText("Praticar").performClick()
        waitForIdle()
        onNodeWithTag("practice-counts").assertIsDisplayed()
    }
}
