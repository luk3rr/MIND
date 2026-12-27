/*
 * Filename: DialogFormsTest.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.ui.app.MindApp
import kotlin.test.Test
import kotlin.test.assertEquals

/** Enter confirms a dialog that asks for one line, and never what destroys. */
@OptIn(ExperimentalTestApi::class)
class DialogFormsTest {
    private val registry = ScriptedWorkspaces(
        mutableListOf(WorkspaceInfo(1, "Biologia", "2026-03-10T15:00:00.000Z")),
    )

    private fun ComposeUiTest.openFolder() {
        val core = ScriptedCore(ScriptedStudy(cards(1)), workspaces = registry)
        setContent { MindApp({ core }, "/data", { NOW }, { 0 }) }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.enter(tag: String, key: Key = Key.Enter) {
        onNodeWithTag(tag).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    @Test
    fun enterCreatesAWorkspace() = runComposeUiTest {
        openFolder()
        onNodeWithTag("workspace-new").performClick()
        onNodeWithTag("workspace-name").performTextReplacement("Estatística")
        enter("workspace-name")

        onNodeWithTag("workspace-name").assertDoesNotExist()
        onNodeWithText("Estatística").assertIsDisplayed()
        assertEquals(2, registry.rows.size)
    }

    @Test
    fun theDoneKeyOfATouchKeyboardRenamesAWorkspace() = runComposeUiTest {
        openFolder()
        chooseFromMenu("workspace-more-1", "rename-1")
        onNodeWithTag("workspace-name").performTextReplacement("Botânica")
        onNodeWithTag("workspace-name").performImeAction()
        waitForIdle()

        assertEquals("Botânica", registry.rows.single().name)
    }

    @Test
    fun aRefusedNameKeepsTheDialogOpen() = runComposeUiTest {
        openFolder()
        onNodeWithTag("workspace-new").performClick()
        onNodeWithTag("workspace-name").performTextReplacement("BIOLOGIA")
        enter("workspace-name", Key.NumPadEnter)

        onNodeWithTag("workspace-error").assertTextContains("Nome já em uso.")
        assertEquals(1, registry.rows.size)
    }

    @Test
    fun enterDoesNotDeleteAWorkspaceEvenWithItsNameTyped() = runComposeUiTest {
        openFolder()
        chooseFromMenu("workspace-more-1", "delete-1")
        onNodeWithTag("workspace-name").performTextInput("Biologia")
        enter("workspace-name")

        onNodeWithTag("workspace-confirm").assertIsDisplayed()
        assertEquals(1, registry.rows.size)
    }
}
