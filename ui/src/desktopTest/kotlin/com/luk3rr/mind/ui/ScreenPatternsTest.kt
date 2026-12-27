/*
 * Filename: ScreenPatternsTest.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test

/** What every screen does the same way: its title, the way back, the explanation and the keys. */
@OptIn(ExperimentalTestApi::class)
class ScreenPatternsTest {
    private fun core() = ScriptedCore(ScriptedStudy(cards(1)), practice = ScriptedPractice(listOf(1, 2)))

    @Test
    fun eachScreenHasTheNameOfItsTab() = runComposeUiTest {
        show(core())
        val titles = mapOf(
            Section.BIBLIOTECA to "Materiais",
            Section.ESTUDAR to "Cards",
            Section.PRATICAR to "Questões",
            Section.CADERNO to "Caderno de erros",
            Section.ESTATISTICAS to "Desempenho",
            Section.CHAT to "Chat",
        )
        titles.forEach { (section, title) ->
            goTo(section)
            waitForIdle()
            onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals(title)
        }
    }

    @Test
    fun theWayBackIsAtTheTopAndNamedAfterWhereItLeads() = runComposeUiTest {
        show(core())
        goTo(Section.PRATICAR)
        onNodeWithTag("open-pending").performClick()
        waitForIdle()
        onNodeWithTag("pending-back").assertIsDisplayed().assertTextEquals("‹ Questões")
        onNodeWithTag("pending-back").performClick()
        waitForIdle()
        onNodeWithTag("practice-counts").assertIsDisplayed()
    }

    @Test
    fun theExplanationOfAScreenIsBehindItsQuestionMark() = runComposeUiTest {
        show(core())
        goTo(Section.ITENS)
        waitForIdle()
        val explanation = "Todos os cards e questões, de qualquer geração. Selecione vários para agir de uma vez."
        onNodeWithText(explanation).assertDoesNotExist()
        onNodeWithTag("screen-help").performClick()
        waitForIdle()
        onNodeWithText(explanation).assertExists()
    }

    @Test
    fun theKeysAreInTheLabelsAndListedBehindTheQuestionMark() = runComposeUiTest {
        show(core())
        goTo(Section.ESTUDAR)
        waitForIdle()
        onNodeWithText("Mostrar resposta (Espaço)").assertIsDisplayed()
        onNodeWithText("Desfazer (Ctrl+Z)").assertExists()
        onNodeWithTag("keyboard-hint").performClick()
        waitForIdle()
        onNodeWithText("avaliar: Errei, Difícil, Bom, Fácil").assertExists()
    }

    @Test
    fun aTouchDeviceShowsNoKeys() = runComposeUiTest {
        show(core(), keyboardHints = false)
        goTo(Section.ESTUDAR)
        waitForIdle()
        onNodeWithText("Mostrar resposta").assertIsDisplayed()
        onNodeWithTag("keyboard-hint").assertDoesNotExist()
    }
}
