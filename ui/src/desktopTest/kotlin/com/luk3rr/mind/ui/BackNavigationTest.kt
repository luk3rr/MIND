/*
 * Filename: BackNavigationTest.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.BackKey
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Esc on the desktop, like the back button of Android, closes what is open, walks the sections and leaves. */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class BackNavigationTest {
    private val keys = BackKey()

    private fun core() = ScriptedCore(ScriptedStudy(cards(1)), practice = ScriptedPractice(listOf(1, 2)))

    /** Esc that nothing inside the window used, as the window hands it over. */
    private fun ComposeUiTest.escape(): Boolean {
        var used = false
        runOnIdle { used = keys.onKey(KeyEvent(Key.Escape, KeyEventType.KeyDown)) }
        waitForIdle()
        return used
    }

    private fun ComposeUiTest.title(text: String) = onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals(text)

    @Test
    fun backWalksTheSectionsAgainThenLeavesForTheWorkspacesWhereTheSystemTakesOver() = runComposeUiTest {
        show(core(), backKey = keys)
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
        show(core(), backKey = keys)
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
        show(core(), backKey = keys)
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
}
