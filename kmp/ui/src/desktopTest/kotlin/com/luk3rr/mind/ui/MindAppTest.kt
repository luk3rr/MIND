/*
 * Filename: MindAppTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.luk3rr.mind.ui.app.NAV_BAR_TAG
import com.luk3rr.mind.ui.app.NAV_RAIL_TAG
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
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
        onNodeWithText("Configurações").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals("Configurações")
        onNodeWithText("Hoje").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals("Hoje")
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
    fun aFolderThatIsNotTheAppsOwnCopyOffersToBecomeOneAfterConfirmation() = runComposeUiTest {
        val core = ScriptedCore(ScriptedStudy(cards(1)), readOnly = true)
        show(core)
        onNodeWithText("Esta pasta ainda não é uma cópia do app novo: ele só lê, não grava.").assertIsDisplayed()
        onNodeWithTag("claim-open").performClick()
        waitForIdle()
        onNodeWithText("Usar esta pasta como minha cópia?").assertIsDisplayed()
        assertEquals(0, core.claimed)
        onNodeWithTag("claim-confirm").performClick()
        waitForIdle()
        assertEquals(1, core.claimed)
        onAllNodesWithTag("claim-open").assertCountEquals(0)
    }

    @Test
    fun theFolderOfTheAppInUseCannotBeClaimed() = runComposeUiTest {
        val core = ScriptedCore(ScriptedStudy(cards(1)), readOnly = true)
        show(core, protectedFolders = setOf("/data/"))
        onNodeWithTag("claim-open").performClick()
        waitForIdle()
        onNodeWithText("Esta é a pasta do MIND em uso. Copie-a para outro lugar e abra a cópia.").assertIsDisplayed()
        assertEquals(0, core.claimed)
        onAllNodesWithTag("claim-confirm").assertCountEquals(0)
    }
}
