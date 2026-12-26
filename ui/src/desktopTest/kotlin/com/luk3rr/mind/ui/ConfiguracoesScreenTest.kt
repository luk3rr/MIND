/*
 * Filename: ConfiguracoesScreenTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.ConnectionResult
import com.luk3rr.mind.core.contract.KeySource
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class ConfiguracoesScreenTest {
    private fun androidx.compose.ui.test.ComposeUiTest.open(settings: ScriptedSettings, readOnly: Boolean = false) {
        show(ScriptedCore(ScriptedStudy(cards(1)), readOnly = readOnly, settings = settings))
        goTo(Section.CONFIGURACOES)
        waitForIdle()
    }

    @Test
    fun theKeyTheModelsTheConsentAndTheCostsAreShown() = runComposeUiTest {
        open(ScriptedSettings(keySource = KeySource.STORED, consentAt = "2026-03-15T12:11:00.000Z"))
        onNodeWithTag("key-status").assertTextContains("guardada neste computador", substring = true)
        onNodeWithTag("model-generation").assertIsDisplayed()
        onNodeWithTag("models-known").performScrollTo().assertTextContains("2 modelos", substring = true)
        onNodeWithTag(
            "consent-status",
        ).performScrollTo().assertTextContains("Autorizado em 2026-03-15", substring = true)
        onNodeWithTag("cost-month").performScrollTo().assertTextContains("Março de 2026")
        onNodeWithTag("cost-total").assertTextContains("US$ 1,38", substring = true)
    }

    @Test
    fun aKeyIsSavedAndTheFieldIsCleared() = runComposeUiTest {
        val settings = ScriptedSettings()
        open(settings)
        onNodeWithTag("key-status").assertTextContains("Nenhuma chave configurada.")
        onNodeWithTag("key-clear").assertIsNotEnabled()
        onNodeWithTag("key-field").performTextReplacement("sk-or-123")
        onNodeWithTag("key-save").performClick()
        waitForIdle()
        onNodeWithTag("settings-notice").assertTextContains("Chave salva.")
        onNodeWithTag("key-status").assertTextContains("guardada", substring = true)
        assertEquals(listOf("save:sk-or-123:null:null"), settings.calls)
    }

    @Test
    fun aKeyFromTheEnvironmentCannotBeRemovedHere() = runComposeUiTest {
        open(ScriptedSettings(keySource = KeySource.ENVIRONMENT))
        onNodeWithTag("key-status").assertTextContains("variável de ambiente", substring = true)
        onNodeWithTag("key-clear").assertIsNotEnabled()
    }

    @Test
    fun theStoredKeyIsRemovedOnlyAfterTheYes() = runComposeUiTest {
        val settings = ScriptedSettings(keySource = KeySource.STORED)
        open(settings)
        onNodeWithTag("key-clear").performClick()
        waitForIdle()
        onNodeWithTag("key-clear-cancel").performClick()
        waitForIdle()
        assertTrue("clearKey" !in settings.calls)

        onNodeWithTag("key-clear").performClick()
        waitForIdle()
        onNodeWithTag("key-clear-confirm").performClick()
        waitForIdle()
        onNodeWithTag("settings-notice").assertTextContains("Chave removida.")
        assertTrue("clearKey" in settings.calls)
    }

    @Test
    fun escClosesTheQuestionAboutTheKey() = runComposeUiTest {
        val settings = ScriptedSettings(keySource = KeySource.STORED)
        open(settings)
        onNodeWithTag("key-clear").performClick()
        escCloses("key-clear-confirm")
        assertTrue("clearKey" !in settings.calls)
    }

    @Test
    fun modelsAndLimitAreSavedAndARefusalSaysWhy() = runComposeUiTest {
        val settings = ScriptedSettings()
        open(settings)
        onNodeWithTag("model-generation").performTextReplacement("dois nomes")
        onNodeWithTag("models-save").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("settings-error").assertTextContains("Informe o identificador do modelo.")
        onNodeWithTag("model-generation").performTextReplacement("openai/gpt-5")
        onNodeWithTag("model-limit").performTextReplacement("12,5")
        onNodeWithTag("models-save").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("settings-notice").assertTextContains("Configurações salvas.")
        assertEquals("save:null:openai/gpt-5:12.5", settings.calls.last())
    }

    @Test
    fun aLimitThatIsNotANumberIsRefusedBeforeAskingTheCore() = runComposeUiTest {
        val settings = ScriptedSettings()
        open(settings)
        onNodeWithTag("model-limit").performTextReplacement("muito")
        onNodeWithTag("models-save").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("settings-error").assertTextContains("Informe o limite mensal como um número.")
        assertTrue(settings.calls.isEmpty())
    }

    @Test
    fun theConsentIsGivenAndTakenBack() = runComposeUiTest {
        val settings = ScriptedSettings()
        open(settings)
        onNodeWithTag("consent-status").performScrollTo().assertTextContains("Não autorizado")
        onNodeWithTag("consent-switch").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("consent-status").assertTextContains("Autorizado em", substring = true)
        onNodeWithTag("consent-switch").performClick()
        waitForIdle()
        assertEquals(listOf("consent:true", "consent:false"), settings.calls)
    }

    @Test
    fun theConnectionTestTellsTheAnswerAndTheCatalogIsRefreshed() = runComposeUiTest {
        val settings = ScriptedSettings(keySource = KeySource.STORED)
        open(settings)
        onNodeWithTag("key-test").performClick()
        waitForIdle()
        onNodeWithTag("settings-notice").assertTextContains("Conexão com o OpenRouter funcionando.")
        settings.connection = ConnectionResult(false, "O OpenRouter recusou a chave. Confira se ela está correta.")
        onNodeWithTag("key-test").performClick()
        waitForIdle()
        onNodeWithTag("settings-error").assertTextContains("recusou a chave", substring = true)
        onNodeWithTag("models-refresh").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("models-known").assertTextContains("3 modelos", substring = true)
    }

    @Test
    fun theCostsMoveFromMonthToMonth() = runComposeUiTest {
        open(ScriptedSettings())
        onNodeWithTag("cost-previous").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("cost-month").assertTextContains("Fevereiro de 2026")
        onNodeWithTag("cost-total").assertTextContains("US$ 0,00", substring = true)
        onNodeWithTag("cost-next").performClick()
        onNodeWithTag("cost-next").performClick()
        waitForIdle()
        onNodeWithTag("cost-month").assertTextContains("Abril de 2026")
    }

    @Test
    fun readOnlyShowsTheSettingsWithoutTheWaysToChangeThem() = runComposeUiTest {
        open(ScriptedSettings(), readOnly = true)
        onNodeWithTag("key-save").assertIsNotEnabled()
        onNodeWithTag("models-save").performScrollTo().assertIsNotEnabled()
    }
}
