/*
 * Filename: MindAppTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.NAV_BAR_TAG
import com.luk3rr.mind.ui.app.NAV_RAIL_TAG
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class MindAppTest {
    @Test
    fun aWideWindowHasTheMenuAtTheSide() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(1))), width = 1000)
        onAllNodesWithTag(NAV_RAIL_TAG).assertCountEquals(1)
        onAllNodesWithTag(NAV_BAR_TAG).assertCountEquals(0)
    }

    @Test
    fun aNarrowWindowHasTheMenuAtTheBottom() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(1))), width = 600)
        onAllNodesWithTag(NAV_BAR_TAG).assertCountEquals(1)
        onAllNodesWithTag(NAV_RAIL_TAG).assertCountEquals(0)
    }

    @Test
    fun theLastSectionOfTheBottomMenuIsReachedBySliding() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(1))), width = 600)
        onNodeWithTag("menu-CONFIGURACOES").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals("Configurações")
        onNodeWithTag("menu-HOJE").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals("Hoje")
    }

    @Test
    fun screensOfTheSameTaskAreTabsOfOneEntryOfTheMenu() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(1))))
        onNodeWithTag("tab-ESTUDAR").assertDoesNotExist()
        goTo(Section.CADERNO)
        waitForIdle()
        onNodeWithTag("menu-ESTUDAR").assertIsSelected()
        onNodeWithTag("tab-CADERNO").assertIsSelected()
        onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals("Caderno de erros")
        // The entry leads back to its first tab; a folder that cannot synchronize has no tabs in the settings.
        goTo(Section.ESTUDAR)
        waitForIdle()
        onNodeWithTag("tab-ESTUDAR").assertIsSelected()
        goTo(Section.CONFIGURACOES)
        waitForIdle()
        onNodeWithTag("tab-CONFIGURACOES").assertDoesNotExist()
    }

    @Test
    fun todayShowsTheCountsTheGoalsAndTheLibrary() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(1, 2, 3))))
        onNodeWithText("Vencidos").assertIsDisplayed()
        onNodeWithText("Meta diária: 0 de 40 cards").assertIsDisplayed()
        onNodeWithText("Tempo hoje: 30 min de 60 min").assertIsDisplayed()
        onNodeWithText("Biblioteca: 2 materiais · 3 cards · 1 questões").assertIsDisplayed()
    }

    @Test
    fun aFolderNotYetReleasedForWritingIsReleasedOnlyAfterConfirmation() = runComposeUiTest {
        val core = ScriptedCore(ScriptedStudy(cards(1)), readOnly = true)
        show(core)
        onNodeWithText("O MIND ainda não grava nesta pasta: por enquanto ele só lê.").assertIsDisplayed()
        onNodeWithTag("claim-open").performClick()
        waitForIdle()
        onNodeWithText("Gravar nesta pasta?").assertIsDisplayed()
        assertEquals(0, core.claimed)
        onNodeWithTag("claim-confirm").performClick()
        waitForIdle()
        assertEquals(1, core.claimed)
        onAllNodesWithTag("claim-open").assertCountEquals(0)
    }

    @Test
    fun escClosesTheQuestionAboutWritingInTheFolder() = runComposeUiTest {
        val core = ScriptedCore(ScriptedStudy(cards(1)), readOnly = true)
        show(core)
        onNodeWithTag("claim-open").performClick()
        escCloses("claim-confirm")
        assertEquals(0, core.claimed)
    }

    @Test
    fun aWorkspaceOfAnEarlierVersionOpensOnlyAfterTheFolderIsReleased() = runComposeUiTest {
        val core = ScriptedCore(ScriptedStudy(cards(1)), readOnly = true).also { it.olderUnclaimed = true }
        show(core)
        onNodeWithText("Gravar nesta pasta?").assertIsDisplayed()
        onNodeWithTag("claim-text").assertTextContains("format-backups", substring = true)
        assertEquals(0, core.claimed)
        onNodeWithTag("claim-confirm").performClick()
        waitForIdle()
        assertEquals(1, core.claimed)
        onNodeWithTag(SCREEN_TITLE_TAG).assertIsDisplayed()
        onAllNodesWithTag("claim-open").assertCountEquals(0)
    }
}
