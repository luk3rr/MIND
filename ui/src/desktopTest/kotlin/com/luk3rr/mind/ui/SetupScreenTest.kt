/*
 * Filename: SetupScreenTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.KeySource
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SetupScreenTest {
    private fun ComposeUiTest.open(settings: ScriptedSettings, readOnly: Boolean = false) {
        show(ScriptedCore(ScriptedStudy(cards(1)), readOnly = readOnly, settings = settings))
        waitForIdle()
    }

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    @Test
    fun theTwoStepsSaveTheKeyAndTheConsentAndEndOnToday() = runComposeUiTest {
        val settings = ScriptedSettings()
        open(settings)
        onNodeWithTag("setup-open").performClick()
        waitForIdle()
        onNodeWithTag("setup-step").assertTextEquals("Passo 1 de 2: chave e modelos")
        onNodeWithTag("key-field").performScrollTo().performTextInput("sk-or-test")
        click("setup-confirm")
        onNodeWithTag("setup-step").assertTextEquals("Passo 2 de 2: privacidade")
        onNodeWithText("O que será enviado").assertIsDisplayed()
        assertEquals("save:sk-or-test:anthropic/claude-haiku-5.5:5.0", settings.calls.single())
        click("setup-confirm")
        onNodeWithTag("setup-step").assertDoesNotExist()
        onNodeWithTag("setup-banner").assertDoesNotExist()
        assertTrue(settings.consentAt != null)
    }

    @Test
    fun aWrongLimitKeepsTheFirstStepAndItCanBeLeftForLater() = runComposeUiTest {
        val settings = ScriptedSettings()
        open(settings)
        onNodeWithTag("setup-open").performClick()
        waitForIdle()
        onNodeWithTag("model-limit").performScrollTo().performTextReplacement("muito")
        click("setup-confirm")
        onNodeWithText("Informe o limite mensal como um número.").assertExists()
        assertTrue(settings.calls.isEmpty())
        click("setup-later")
        onNodeWithTag("setup-banner").assertIsDisplayed()
    }

    @Test
    fun choosingASectionLeavesTheSetup() = runComposeUiTest {
        open(ScriptedSettings(KeySource.STORED))
        onNodeWithTag("setup-open").performClick()
        goTo(Section.TEMPO)
        waitForIdle()
        onNodeWithTag("setup-step").assertDoesNotExist()
        onNodeWithTag("setup-banner").assertIsDisplayed()
    }

    @Test
    fun nothingIsAskedWhenAllIsSetOrTheFolderIsOnlyRead() = runComposeUiTest {
        open(ScriptedSettings(), readOnly = true)
        onNodeWithTag("setup-banner").assertDoesNotExist()
    }

    @Test
    fun theNoticeCanBePutOffAndBroughtBackFromTheSettings() = runComposeUiTest {
        open(ScriptedSettings())
        onNodeWithTag("setup-dismiss").performClick()
        goTo(Section.TEMPO)
        waitForIdle()
        onNodeWithTag("setup-banner").assertDoesNotExist()
        goTo(Section.CONFIGURACOES)
        waitForIdle()
        click("setup-show-notice")
        onNodeWithTag("setup-banner").assertIsDisplayed()
        onNodeWithTag("setup-show-notice").assertDoesNotExist()
    }
}
