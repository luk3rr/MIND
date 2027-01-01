/*
 * Filename: StudySessionTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.STUDY_SCREEN_TAG
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class StudySessionTest {
    @Test
    fun aSessionShowsTheAnswerRatesTheCardAndEndsWhenTheQueueIsEmpty() = runComposeUiTest {
        val study = ScriptedStudy(cards(7))
        val time = ScriptedTime()
        show(ScriptedCore(study, time))
        onNodeWithTag("study-now").performClick()
        waitForIdle()
        onNodeWithText("Pergunta 7").assertIsDisplayed()
        onNodeWithTag("reveal").performClick()
        waitForIdle()
        onNodeWithText("Resposta 7").assertIsDisplayed()
        onNodeWithText("3 d").assertIsDisplayed()
        onNodeWithTag("rate-3").performClick()
        waitForIdle()
        assertEquals(listOf(7 to 3), study.rated)
        assertEquals(setOf<Int?>(7), time.interactions.toSet(), "the card on screen is what is counted")
        assertTrue(time.interactions.size >= 2, "showing the answer and rating each count as study")
        onNodeWithTag("empty-title").assertIsDisplayed()
        onNodeWithText("Sessão concluída: 1 cards em 0 min.").assertIsDisplayed()
    }

    @Test
    fun aRatingThatCannotBeSavedKeepsTheCardAndCanBeSentAgain() = runComposeUiTest {
        val study = ScriptedStudy(cards(7), failRating = true)
        show(ScriptedCore(study))
        onNodeWithTag("study-now").performClick()
        waitForIdle()
        onNodeWithTag("reveal").performClick()
        onNodeWithTag("rate-1").performClick()
        waitForIdle()
        onNodeWithText("Resposta 7").assertIsDisplayed()
        onNodeWithTag("retry").assertIsDisplayed()
        assertTrue(study.rated.isEmpty())
        study.failRating = false
        onNodeWithTag("retry").performClick()
        waitForIdle()
        assertEquals(listOf(7 to 1), study.rated)
    }

    @Test
    fun undoingBringsTheLastCardBackAndAskingForMoreNewCardsRaisesTheLimit() = runComposeUiTest {
        val study = ScriptedStudy(cards(7, 8)).also { it.newWaiting = 20 }
        show(ScriptedCore(study))
        onNodeWithTag("study-now").performClick()
        waitForIdle()
        onNodeWithTag("reveal").performClick()
        onNodeWithTag("rate-2").performClick()
        waitForIdle()
        onNodeWithText("Pergunta 8").assertIsDisplayed()
        onNodeWithTag("undo").performClick()
        waitForIdle()
        assertEquals(1, study.undone)
        onNodeWithText("Pergunta 7").assertIsDisplayed()
        repeat(2) {
            onNodeWithTag("reveal").performClick()
            onNodeWithTag("rate-4").performClick()
            waitForIdle()
        }
        onNodeWithTag("more-new").performClick()
        waitForIdle()
        assertEquals(10, study.extraNewAsked)
    }

    @Test
    fun anEmptyQueueSaysWhenTheNextCardComesBackInLocalTime() = runComposeUiTest {
        val study = ScriptedStudy(emptyList()).also { it.waitingDue = "2026-03-10T16:00:00.000Z" }
        show(ScriptedCore(study))
        onNodeWithTag("study-now").performClick()
        waitForIdle()
        onNodeWithText("Seu próximo card volta às 16:00", substring = true).assertIsDisplayed()
    }

    @Test
    fun theSettingsDialogRefusesWhatIsWrongAndKeepsTheReason() = runComposeUiTest {
        val study = ScriptedStudy(cards(7))
        show(ScriptedCore(study))
        onNodeWithTag("study-now").performClick()
        waitForIdle()
        onNodeWithText("Ajustes").performClick()
        waitForIdle()
        onNodeWithText("Cards novos por dia").performTextClearance()
        onNodeWithText("Cards novos por dia").performTextInput("900")
        onNodeWithTag("settings-save").performClick()
        waitForIdle()
        onNodeWithText("Use de 0 a 500.").assertIsDisplayed()
        assertEquals(900, study.savedSettings.single().newPerDay)
    }

    @Test
    fun resizingTheWindowKeepsTheSessionAndTheRevealedAnswer() = runComposeUiTest {
        val study = ScriptedStudy(cards(7, 8))
        val width = mutableStateOf(1000)
        setContent {
            Box(Modifier.width(width.value.dp).fillMaxHeight()) {
                MindApp({ ScriptedCore(study) }, "/data", { NOW }, { 0 })
            }
        }
        onNodeWithText("Abrir").performClick()
        onNodeWithTag("open-1").performClick()
        waitForIdle()
        onNodeWithTag("study-now").performClick()
        waitForIdle()
        onNodeWithTag("reveal").performClick()
        onNodeWithTag("rate-3").performClick()
        waitForIdle()
        onNodeWithTag("reveal").performClick()
        waitForIdle()
        width.value = 600
        waitForIdle()
        onNodeWithText("Resposta 8").assertIsDisplayed()
        assertTrue(onNodeWithTag("undo").isDisplayed(), "the rating that was given is still known")
        onNodeWithTag("undo").assertIsEnabled()
    }

    @Test
    fun theKeyboardShowsTheAnswerWithSpaceAndRatesWithTheNumbers() = runComposeUiTest {
        val study = ScriptedStudy(cards(7))
        show(ScriptedCore(study))
        onNodeWithTag("study-now").performClick()
        waitForIdle()
        onNodeWithTag(STUDY_SCREEN_TAG).requestFocus()
        onNodeWithTag(STUDY_SCREEN_TAG).performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        onNodeWithText("Resposta 7").assertIsDisplayed()
        onNodeWithTag(STUDY_SCREEN_TAG).performKeyInput { pressKey(Key.Three) }
        waitForIdle()
        assertEquals(listOf(7 to 3), study.rated)
    }
}
