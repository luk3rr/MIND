/*
 * Filename: BackNavigationTest.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Esc on the desktop, like the back button of Android, closes what is open, walks the sections and leaves. */
@OptIn(ExperimentalTestApi::class)
class BackNavigationTest {
    private val back = TestBack()

    private fun core() = ScriptedCore(ScriptedStudy(cards(1)), practice = ScriptedPractice(listOf(1, 2)))

    private fun ComposeUiTest.escape(): Boolean = with(back) { press() }

    private fun ComposeUiTest.title(text: String) = onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals(text)

    @Test
    fun backWalksTheSectionsAgainThenLeavesForTheWorkspacesWhereTheSystemTakesOver() = runComposeUiTest {
        show(core(), back = back)
        goTo(Section.BIBLIOTECA)
        goTo(Section.CONFIGURACOES)
        title("Configurações")

        assertTrue(escape())
        title("Biblioteca")
        assertTrue(escape())
        title("Hoje")
        assertTrue(escape())
        onNodeWithTag("workspace-new").assertIsDisplayed()
        // On the list of workspaces the key is left alone: on Android the system closes the app.
        assertFalse(escape())
        onNodeWithTag("workspace-new").assertIsDisplayed()
    }

    @Test
    fun aSectionVisitedTwiceIsWalkedOnlyOnce() = runComposeUiTest {
        show(core(), back = back)
        goTo(Section.BIBLIOTECA)
        goTo(Section.CONFIGURACOES)
        goTo(Section.BIBLIOTECA)
        assertTrue(escape())
        title("Configurações")
        assertTrue(escape())
        title("Hoje")
    }

    @Test
    fun backClosesTheScreenOpenOverASectionBeforeLeavingIt() = runComposeUiTest {
        show(core(), back = back)
        goTo(Section.PRATICAR)
        onNodeWithTag("open-pending").performClick()
        waitForIdle()
        onNodeWithTag("pending-empty").assertIsDisplayed()

        assertTrue(escape())
        onNodeWithTag("pending-empty").assertDoesNotExist()
        onNodeWithTag("practice-counts").assertIsDisplayed()
        // The menu entry opened its first tab (Estudar) before the tab of the practice.
        assertTrue(escape())
        title("Estudar")
        assertTrue(escape())
        title("Hoje")
    }

    @Test
    fun aDialogClosesBeforeTheScreenUnderItMoves() = runComposeUiTest {
        show(core(), back = back)
        goTo(Section.ESTUDAR)
        onNodeWithTag("novo-open").performClick()
        waitForIdle()
        onNodeWithTag("novo-save").assertIsDisplayed()

        assertTrue(escape())
        onNodeWithTag("novo-save").assertDoesNotExist()
        title("Estudar")
    }

    @Test
    fun aFieldIsLeftBeforeItsDialogClosesAndKeepsWhatWasTyped() = runComposeUiTest {
        show(core(), back = back)
        goTo(Section.ESTUDAR)
        onNodeWithTag("novo-open").performClick()
        onNodeWithTag("novo-front").performTextInput("meio digitado")
        onNodeWithTag("novo-front").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("novo-front").assertIsNotFocused().assertTextContains("meio digitado")
        escCloses("novo-save")
        title("Estudar")
    }

    @Test
    fun aMenuInsideADialogClosesBeforeTheDialog() = runComposeUiTest {
        show(core(), back = back)
        goTo(Section.ESTUDAR)
        onNodeWithTag("novo-open").performClick()
        onNodeWithTag("novo-material").performScrollTo().performClick()
        waitForIdle()
        assertTrue(escape())
        onNodeWithTag("novo-save").assertExists()
        assertTrue(escape())
        onNodeWithTag("novo-save").assertDoesNotExist()
        title("Estudar")
    }
}
