/*
 * Filename: WorkspaceArrivalTest.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.sync.DataChanged
import com.luk3rr.mind.core.sync.WORKSPACE_DELETED
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/** The list of workspaces follows what synchronization adds and deletes while it is on screen. */
@OptIn(ExperimentalTestApi::class)
class WorkspaceArrivalTest {
    private val workspaces = ScriptedWorkspaces(
        mutableListOf(
            WorkspaceInfo(1, "Biologia", "2026-03-10T15:00:00.000Z"),
            WorkspaceInfo(2, "Cálculo", "2026-03-11T15:00:00.000Z"),
        ),
    )
    private val sync = ScriptedSync(status())

    private fun ComposeUiTest.openFolder() {
        val core = ScriptedCore(ScriptedStudy(cards(1)), workspaces = workspaces)
        setContent {
            com.luk3rr.mind.ui.app.MindApp({ core }, "/data", { NOW }, { 0 }, openSync = { _, _ -> sync })
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.shows(tag: String) = onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun aWorkspaceThatArrivesWholeAppearsWithTheListOpen() = runComposeUiTest {
        openFolder()
        assertTrue(!shows("open-3"))

        workspaces.rows += WorkspaceInfo(3, "Direito", "2026-03-12T15:00:00.000Z")
        runBlocking { sync.changes.emit(DataChanged("sync-3", 3, setOf("item"), null)) }

        waitUntil(timeoutMillis = 5_000) { shows("open-3") }
        onNodeWithText("Direito").assertIsDisplayed()
    }

    @Test
    fun aWorkspaceDeletedOnAnotherDeviceLeavesTheList() = runComposeUiTest {
        openFolder()
        workspaces.rows.removeAll { it.id == 2 }
        runBlocking { sync.changes.emit(DataChanged("sync-2", 2, setOf(WORKSPACE_DELETED), null)) }

        waitUntil(timeoutMillis = 5_000) { !shows("open-2") }
        onNodeWithTag("backup-notice").assertIsDisplayed()
    }

    @Test
    fun theOpenWorkspaceDeletedOnAnotherDeviceGoesBackToTheList() = runComposeUiTest {
        openFolder()
        onNodeWithTag("open-1").performScrollTo().performClick()
        waitForIdle()
        assertTrue(!shows("workspace-new"))

        workspaces.rows.removeAll { it.id == 1 }
        runBlocking { sync.changes.emit(DataChanged("sync-1", 1, setOf(WORKSPACE_DELETED), null)) }

        waitUntil(timeoutMillis = 5_000) { shows("workspace-new") }
        assertTrue(!shows("open-1"))
        onNodeWithTag("backup-notice").assertIsDisplayed()
    }
}
