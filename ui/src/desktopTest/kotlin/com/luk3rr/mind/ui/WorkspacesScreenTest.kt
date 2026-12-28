/*
 * Filename: WorkspacesScreenTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.ui.app.WORKSPACE_MENU_TAG
import kotlin.test.Test
import kotlin.test.assertEquals

private fun twoWorkspaces() = ScriptedWorkspaces(
    mutableListOf(
        WorkspaceInfo(1, "Biologia", "2026-03-10T15:00:00.000Z"),
        WorkspaceInfo(2, "Cálculo", "2026-03-11T15:00:00.000Z"),
    ),
)

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class WorkspacesScreenTest {
    private fun core(registry: ScriptedWorkspaces = twoWorkspaces()) =
        ScriptedCore(ScriptedStudy(cards(1)), workspaces = registry)

    private fun androidx.compose.ui.test.ComposeUiTest.openFolder(core: ScriptedCore) {
        setContent {
            AttachBack()
            com.luk3rr.mind.ui.app.MindApp({ core }, "/data", { NOW }, { 0 })
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
    }

    @Test
    fun aNewWorkspaceIsCreatedAndListed() = runComposeUiTest {
        val registry = twoWorkspaces()
        openFolder(core(registry))
        onNodeWithTag("workspace-new").performClick()
        onNodeWithTag("workspace-name").performTextReplacement("  Estatística  ")
        onNodeWithTag("workspace-confirm").performClick()
        waitForIdle()
        onNodeWithText("Estatística").assertIsDisplayed()
        assertEquals(3, registry.rows.size)
    }

    @Test
    fun escClosesEachDialogOfTheWorkspaces() = runComposeUiTest {
        openFolder(core())
        onNodeWithTag("workspace-new").performClick()
        escCloses("workspace-name")
        chooseFromMenu("workspace-more-2", "rename-2")
        escCloses("workspace-name")
        chooseFromMenu("workspace-more-2", "delete-2")
        escCloses("workspace-confirm")
    }

    @Test
    fun aNameThatIsAlreadyInUseIsRefusedWithTheReason() = runComposeUiTest {
        val registry = twoWorkspaces()
        openFolder(core(registry))
        onNodeWithTag("workspace-new").performClick()
        onNodeWithTag("workspace-name").performTextReplacement("CÁLCULO")
        onNodeWithTag("workspace-confirm").performClick()
        waitForIdle()
        onNodeWithText("Nome já em uso.").assertIsDisplayed()
        assertEquals(2, registry.rows.size)
    }

    @Test
    fun aWorkspaceIsRenamed() = runComposeUiTest {
        val registry = twoWorkspaces()
        openFolder(core(registry))
        chooseFromMenu("workspace-more-2", "rename-2")
        onNodeWithTag("workspace-name").performTextReplacement("Cálculo II")
        onNodeWithTag("workspace-confirm").performClick()
        waitForIdle()
        onNodeWithText("Cálculo II").assertIsDisplayed()
        assertEquals("Cálculo II", registry.rows.last().name)
    }

    @Test
    fun anArchivedWorkspaceLeavesTheListAndIsRestoredFromTheFoldedOnes() = runComposeUiTest {
        val registry = twoWorkspaces()
        openFolder(core(registry))
        onNodeWithTag("archived-fold").assertDoesNotExist()
        chooseFromMenu("workspace-more-2", "archive-2")
        waitForIdle()
        onNodeWithTag("open-2").assertDoesNotExist()
        onNodeWithText("Arquivados (1)").assertIsDisplayed()
        onNodeWithTag("restore-2").assertDoesNotExist()
        onNodeWithTag("archived-fold").performClick()
        onNodeWithTag("restore-2").performClick()
        waitForIdle()
        onNodeWithTag("open-2").assertIsDisplayed()
        onNodeWithTag("archived-fold").assertDoesNotExist()
        assertEquals(null, registry.rows.last().archivedAt)
    }

    @Test
    fun deletingOnlyWorksAfterTypingTheName() = runComposeUiTest {
        val registry = twoWorkspaces()
        openFolder(core(registry))
        chooseFromMenu("workspace-more-2", "delete-2")
        onNodeWithText("Isso não pode ser desfeito.", substring = true).assertIsDisplayed()
        onNodeWithTag("workspace-confirm").assertIsNotEnabled()
        onNodeWithTag("workspace-name").performTextReplacement("Cálcu")
        onNodeWithTag("workspace-confirm").assertIsNotEnabled()
        onNodeWithTag("workspace-name").performTextReplacement("Cálculo")
        onNodeWithTag("workspace-confirm").assertIsEnabled().performClick()
        waitForIdle()
        assertEquals(listOf("Biologia"), registry.rows.map { it.name })
    }

    @Test
    fun aFolderThatIsNotTheAppsOwnCopyExplainsWhyNothingChanges() = runComposeUiTest {
        val registry = twoWorkspaces().also { it.refusal = "A gravação ainda não foi liberada nesta pasta." }
        openFolder(core(registry))
        onNodeWithTag("workspace-new").performClick()
        onNodeWithTag("workspace-name").performTextReplacement("Nova")
        onNodeWithTag("workspace-confirm").performClick()
        waitForIdle()
        onNodeWithTag("workspace-error").assertIsDisplayed()
        assertEquals(2, registry.rows.size)
    }

    @Test
    fun noWorkspaceYetInvitesTheFirstOne() = runComposeUiTest {
        openFolder(core(ScriptedWorkspaces(mutableListOf())))
        onNodeWithTag("workspaces-empty").assertIsDisplayed()
    }

    @Test
    fun insideAWorkspaceThereIsAWayBackToTheList() = runComposeUiTest {
        show(core())
        onNodeWithTag(WORKSPACE_MENU_TAG).performClick()
        onNodeWithTag("back-to-workspaces").performClick()
        waitForIdle()
        onNodeWithTag("workspace-new").assertIsDisplayed()
    }

    @Test
    fun aWorkspaceCardAnswersToTheRightButtonAndToALongTouch() = runComposeUiTest {
        openFolder(core(twoWorkspaces()))
        // The card itself offers only "Abrir" and "Mais".
        onNodeWithTag("open-2").assertIsDisplayed()
        onNodeWithTag("rename-2").assertDoesNotExist()
        onNodeWithTag("delete-2").assertDoesNotExist()
        onNodeWithTag("workspace-more-2").assertTextContains("Mais")
        onNodeWithTag("context-rename-2").assertDoesNotExist()
        onNodeWithText("Cálculo").performMouseInput { rightClick() }
        waitForIdle()
        onNodeWithTag("context-rename-2").performClick()
        onNodeWithTag("workspace-name").assertExists()
        onNodeWithText("Cancelar").performClick()
        onNodeWithText("Cálculo").performTouchInput { longClick() }
        waitForIdle()
        onNodeWithTag("context-delete-2").assertExists()
    }
}
