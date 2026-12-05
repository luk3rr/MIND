/*
 * Filename: QuickSwitcherTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.QuickSwitch
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** "Ir para": going to a section by its name. */
@OptIn(ExperimentalTestApi::class)
class QuickSwitcherTest {
    @Test
    fun aSectionIsFoundByNameAndOpenedWithTheKeyboard() = runComposeUiTest {
        val switch = QuickSwitch()
        assertFalse(switch.show(), "there is nowhere to go before a workspace is open")
        show(ScriptedCore(ScriptedStudy(cards(7))), quickSwitch = switch)

        runOnIdle { assertTrue(switch.show()) }
        waitForIdle()
        onNodeWithTag("switch-query").performTextInput("estatisticas")
        waitForIdle()
        onNodeWithTag("switch-ESTATISTICAS").assertIsDisplayed()
        onNodeWithTag("switch-HOJE").assertDoesNotExist()
        onNodeWithTag("switch-query").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()

        onNodeWithTag("switch-query").assertDoesNotExist()
        onNodeWithTag(SCREEN_TITLE_TAG).assertTextContains("Estatísticas")
    }

    @Test
    fun theArrowsChooseAmongTheSectionsThatMatch() = runComposeUiTest {
        val switch = QuickSwitch()
        show(ScriptedCore(ScriptedStudy(cards(7))), quickSwitch = switch)

        runOnIdle { switch.show() }
        waitForIdle()
        onNodeWithTag("switch-query").performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionUp)
        }
        waitForIdle()
        onNodeWithTag("switch-BIBLIOTECA").assertIsSelected()
        onNodeWithTag("switch-query").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNodeWithTag("switch-query").assertDoesNotExist()

        onNodeWithTag(SCREEN_TITLE_TAG).assertTextContains("Biblioteca", substring = true)
    }
}
