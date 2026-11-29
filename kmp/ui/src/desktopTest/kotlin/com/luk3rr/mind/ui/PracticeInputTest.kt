/*
 * Filename: PracticeInputTest.kt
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
class PracticeInputTest {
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
    fun theKeyboardHintAndTheShortcutsExistOnlyOnTheDesktop() = runComposeUiTest {
        val practice = ScriptedPractice(listOf(1))
        show(core(practice))
        onNodeWithText("Praticar").performClick()
        onNodeWithTag("keyboard-hint").assertIsDisplayed()
        onNodeWithTag(com.luk3rr.mind.ui.app.PRACTICE_SCREEN_TAG).performKeyInput {
            keyDown(Key.B)
            keyUp(Key.B)
            keyDown(Key.Enter)
            keyUp(Key.Enter)
        }
        waitForIdle()
        assertEquals("B", practice.answers.single().answer)
    }

    @Test
    fun theTabletHasNoKeyboardHintButKeepsEveryButton() = runComposeUiTest {
        show(core(), width = 700, keyboardHints = false)
        onNodeWithText("Praticar").performClick()
        onNodeWithTag("keyboard-hint").assertDoesNotExist()
        onNodeWithTag("skip").assertIsDisplayed()
        onNodeWithTag("answer").assertIsDisplayed()
    }

    @Test
    fun aReadOnlyFolderCannotSendAnswers() = runComposeUiTest {
        show(core(readOnly = true))
        onNodeWithText("Praticar").performClick()
        onNodeWithText("Somente leitura: as respostas não são gravadas nesta pasta.").assertIsDisplayed()
        onNodeWithTag("option-B").performClick()
        onNodeWithTag("answer").assertIsNotEnabled()
    }

    @Test
    fun practicingRegistersActivityOfThePractice() = runComposeUiTest {
        val core = core()
        show(core)
        onNodeWithText("Praticar").performClick()
        waitForIdle()
        assertEquals(listOf<Int?>(1), core.time.interactions)
    }
}
