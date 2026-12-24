/*
 * Filename: CardFlipTest.kt
 * Created on: December 23, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.STUDY_SCREEN_TAG
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val EARLY_MS = 50L
private const val AFTER_MS = 1_000L

@OptIn(ExperimentalTestApi::class)
class CardFlipTest {
    private fun ComposeUiTest.study(study: ScriptedStudy, memory: Prefs = Prefs()) {
        show(ScriptedCore(study), memory = memory)
        onNodeWithTag("study-now").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.press(key: Key) {
        onNodeWithTag(STUDY_SCREEN_TAG).performKeyInput { pressKey(key) }
    }

    private fun ComposeUiTest.has(tag: String) = onAllNodes(androidx.compose.ui.test.hasTestTag(tag))
        .fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.cardLeft() = onNodeWithTag("study-card").fetchSemanticsNode().positionInRoot.x

    @Test
    fun theCardShowsItsFrontUntilHalfOfTheTurnAndThenItsBack() = runComposeUiTest {
        study(ScriptedStudy(cards(7)))
        mainClock.autoAdvance = false
        onNodeWithTag("reveal").performClick()
        mainClock.advanceTimeBy(EARLY_MS)

        assertTrue(has("card-front") && !has("card-back"), "the front is still turning away")
        mainClock.advanceTimeBy(AFTER_MS)

        assertTrue(has("card-back") && !has("card-front"), "the back has taken its place")
        onNodeWithText("Pergunta 7").assertIsDisplayed()
        onNodeWithText("Resposta 7").assertIsDisplayed()
    }

    @Test
    fun aNumberRatesWhileTheCardIsStillTurning() = runComposeUiTest {
        val study = ScriptedStudy(cards(7, 8))
        study(study)
        onNodeWithTag(STUDY_SCREEN_TAG).requestFocus()
        mainClock.autoAdvance = false
        press(Key.Spacebar)
        mainClock.advanceTimeBy(EARLY_MS)
        press(Key.Three)
        mainClock.advanceTimeBy(EARLY_MS)

        assertEquals(listOf(7 to 3), study.rated)
    }

    @Test
    fun theNextCardSlidesIn() = runComposeUiTest {
        study(ScriptedStudy(cards(7, 8)))
        val rest = cardLeft()
        onNodeWithTag("reveal").performClick()
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithTag("rate-3").performClick()
        mainClock.advanceTimeBy(EARLY_MS)

        assertTrue(cardLeft() > rest, "the next card comes from the side")
        mainClock.advanceTimeBy(AFTER_MS)
        assertEquals(rest, cardLeft())
    }

    @Test
    fun withTheAnimationsOffTheAnswerAndTheNextCardAreThereAtOnce() = runComposeUiTest {
        val memory = Prefs().also { it.chosen["card-animation"] = "off" }
        study(ScriptedStudy(cards(7, 8)), memory)
        val rest = cardLeft()
        mainClock.autoAdvance = false
        onNodeWithTag("reveal").performClick()
        mainClock.advanceTimeBy(EARLY_MS)
        assertTrue(has("card-back"))

        onNodeWithTag("rate-3").performClick()
        mainClock.advanceTimeBy(EARLY_MS)
        assertEquals(rest, cardLeft())
    }

    @Test
    fun theAnimationsOfTheCardAreTurnedOffInTheSettingsAndTheChoiceIsKept() = runComposeUiTest {
        val memory = Prefs()
        show(ScriptedCore(ScriptedStudy(cards(7))), memory = memory)
        goTo(com.luk3rr.mind.ui.app.Section.CONFIGURACOES)
        onNodeWithTag("card-animations").performScrollTo().assertIsOn()

        onNodeWithTag("card-animations").performClick()
        waitForIdle()

        onNodeWithTag("card-animations").assertIsOff()
        assertEquals("off", memory.chosen["card-animation"])
    }
}
