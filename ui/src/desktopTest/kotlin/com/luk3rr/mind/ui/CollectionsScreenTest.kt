/*
 * Filename: CollectionsScreenTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.WORKSPACE_MENU_TAG
import kotlin.test.Test
import kotlin.test.assertEquals

private fun workspaces() = ScriptedWorkspaces(
    mutableListOf(
        WorkspaceInfo(1, "Biologia", "2026-03-10T15:00:00.000Z"),
        WorkspaceInfo(2, "Cálculo", "2026-03-11T15:00:00.000Z"),
        WorkspaceInfo(3, "Química", "2026-03-12T15:00:00.000Z"),
    ),
)

private fun collections() = ScriptedCollections(
    mutableListOf(
        ScriptedCollection("c1", "Concurso A", mutableSetOf(1, 2)),
        ScriptedCollection("c2", "Concurso B", mutableSetOf(2)),
    ),
)

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions", "LargeClass") // one test per behaviour
class CollectionsScreenTest {
    private fun core(collections: ScriptedCollections = collections()) =
        ScriptedCore(ScriptedStudy(cards(1)), workspaces = workspaces(), collections = collections)

    private fun androidx.compose.ui.test.ComposeUiTest.openFolder(core: ScriptedCore) {
        setContent {
            AttachBack()
            com.luk3rr.mind.ui.app.MindApp({ core }, "/data", { NOW }, { 0 })
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
    }

    @Test
    fun theCollectionsAreListedWithHowManyWorkspacesEachHas() = runComposeUiTest {
        openFolder(core())
        onNodeWithTag("collection-panel").assertIsDisplayed()
        onNodeWithTag("collection-c1").assertIsDisplayed()
        onNodeWithTag("collection-none").assertIsDisplayed()
        onNodeWithTag("collections-of-2").assertIsDisplayed()
    }

    @Test
    fun choosingACollectionNarrowsTheWorkspaces() = runComposeUiTest {
        openFolder(core())
        onNodeWithTag("collection-c2").performClick()
        waitForIdle()
        onNodeWithTag("open-2").assertIsDisplayed()
        onAllNodesWithTag("open-1").assertCountEquals(0)
        onNodeWithTag("collection-none").performClick()
        waitForIdle()
        onNodeWithTag("open-3").assertIsDisplayed()
        onAllNodesWithTag("open-2").assertCountEquals(0)
        onNodeWithTag("collection-all").performClick()
        waitForIdle()
        onNodeWithTag("open-1").assertIsDisplayed()
    }

    @Test
    fun aNewCollectionIsMadeAndAnUsedNameIsRefusedWithTheReason() = runComposeUiTest {
        val data = collections()
        openFolder(core(data))
        onNodeWithTag("collection-new").performClick()
        onNodeWithTag("collection-name").performTextReplacement("concurso a")
        onNodeWithTag("collection-confirm").performClick()
        waitForIdle()
        onNodeWithText("Já existe uma coleção com esse nome.").assertIsDisplayed()
        onNodeWithTag("collection-name").performTextReplacement("Residência")
        onNodeWithTag("collection-confirm").performClick()
        waitForIdle()
        onNodeWithText("Residência").assertIsDisplayed()
        assertEquals(3, data.rows.size)
    }

    @Test
    fun aCollectionIsRenamedAndDeletedLeavingItsWorkspaces() = runComposeUiTest {
        val data = collections()
        openFolder(core(data))
        onNodeWithTag("collection-more-c1").assertTextContains("Mais").performClick()
        onNodeWithTag("collection-rename-c1").performClick()
        onNodeWithTag("collection-name").performTextReplacement("Concurso Z")
        onNodeWithTag("collection-confirm").performClick()
        waitForIdle()
        assertEquals("Concurso Z", data.rows.first().name)
        onNodeWithTag("collection-more-c1").performClick()
        onNodeWithTag("collection-delete-c1").performClick()
        onNodeWithText("continuam como estão", substring = true).assertIsDisplayed()
        onNodeWithTag("collection-delete-confirm").performClick()
        waitForIdle()
        assertEquals(listOf("c2"), data.rows.map { it.uid })
        onNodeWithTag("open-1").assertIsDisplayed()
    }

    @Test
    fun theCollectionsOfAWorkspaceAreMarkedInOneDialog() = runComposeUiTest {
        val data = collections()
        openFolder(core(data))
        chooseFromMenu("workspace-more-3", "collections-3")
        onNodeWithTag("assign-c2").performClick()
        onNodeWithTag("collection-name").performTextReplacement("Nova")
        onNodeWithTag("assign-confirm").performClick()
        waitForIdle()
        assertEquals(setOf(2, 3), data.rows.first { it.uid == "c2" }.workspaceIds)
        assertEquals(setOf(3), data.rows.first { it.name == "Nova" }.workspaceIds)
    }

    @Test
    fun escClosesEachDialogOfTheCollections() = runComposeUiTest {
        openFolder(core())
        onNodeWithTag("collection-new").performClick()
        escCloses("collection-name")
        onNodeWithTag("collection-more-c1").performClick()
        onNodeWithTag("collection-rename-c1").performClick()
        escCloses("collection-name")
        onNodeWithTag("collection-more-c1").performClick()
        onNodeWithTag("collection-delete-c1").performClick()
        escCloses("collection-delete-confirm")
        chooseFromMenu("workspace-more-3", "collections-3")
        escCloses("assign-confirm")
    }

    @Test
    fun escClosesTheDrawerOfTheCollectionsInANarrowWindow() = runComposeUiTest {
        setContent {
            AttachBack()
            Box(Modifier.width(500.dp).fillMaxHeight()) {
                com.luk3rr.mind.ui.app.MindApp({ core() }, "/data", { NOW }, { 0 })
            }
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
        onNodeWithTag("collections-open").performClick()
        escCloses("collection-new")
        onNodeWithTag("collections-open").assertExists()
    }

    @Test
    fun aFolderThatIsOnlyReadCannotChangeTheCollections() = runComposeUiTest {
        openFolder(core(collections().also { it.writable = false }))
        onNodeWithTag("collection-readonly").assertIsDisplayed()
        onAllNodesWithTag("collection-new").assertCountEquals(0)
        onAllNodesWithTag("collection-more-c1").assertCountEquals(0)
        onNodeWithTag("collection-c1").performClick()
        waitForIdle()
        onNodeWithTag("open-1").assertIsDisplayed()
        onNodeWithTag("workspace-more-1").performClick()
        onNodeWithTag("rename-1").assertExists()
        onAllNodesWithTag("collections-1").assertCountEquals(0)
    }

    @Test
    fun workspacesOfACollectionThatAreNotOnThisDeviceAreCounted() = runComposeUiTest {
        openFolder(core(collections().also { it.absent = 2 }))
        onNodeWithTag("collection-c1").performClick()
        waitForIdle()
        onNodeWithText("2 workspaces desta coleção não estão neste aparelho.").assertIsDisplayed()
    }

    @Test
    fun theMenuOfWorkspacesGroupsThemByCollection() = runComposeUiTest {
        show(core())
        onNodeWithTag(WORKSPACE_MENU_TAG).performClick()
        waitForIdle()
        onNodeWithTag("switch-group-c1").assertIsDisplayed()
        onNodeWithTag("switch-group-c2").assertIsDisplayed()
        onNodeWithTag("switch-group-none").assertIsDisplayed()
        onNodeWithTag("switch-workspace-2").assertIsDisplayed()
        onNodeWithTag("switch-workspace-3").assertIsDisplayed()
    }

    @Test
    fun theFilterOfThePlanNarrowsTheQueueToACollection() = runComposeUiTest {
        val planning = ScriptedPlanning("Álgebra" to null, "Biologia" to 5).also {
            it.collections = listOf(
                com.luk3rr.mind.core.collections.CollectionRef("c1", "Concurso A", setOf("u1")),
            )
            it.place("s1", "c1")
        }
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning))
        goTo(Section.PLANO)
        waitForIdle()
        onNodeWithTag("subject-s0").assertIsDisplayed()
        onNodeWithTag("filter-collection").performClick()
        onNodeWithTag("filter-collection-1").performClick()
        waitForIdle()
        onNodeWithTag("subject-s1").assertIsDisplayed()
        onAllNodesWithTag("subject-s0").assertCountEquals(0)
    }

    @Test
    fun aNarrowWindowKeepsTheCollectionsInADrawer() = runComposeUiTest {
        setContent {
            Box(Modifier.width(500.dp).fillMaxHeight()) {
                com.luk3rr.mind.ui.app.MindApp({ core() }, "/data", { NOW }, { 0 })
            }
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
        onAllNodesWithTag("collection-panel").assertCountEquals(0)
        onNodeWithTag("collections-open").performClick()
        waitForIdle()
        onNodeWithTag("collection-panel").assertIsDisplayed()
        onNodeWithTag("collection-c2").performClick()
        waitForIdle()
        onAllNodesWithTag("collection-panel").assertCountEquals(0)
        onNodeWithTag("open-2").assertIsDisplayed()
    }

    private val chooser: com.luk3rr.mind.ui.app.BackupChooser = {
        object : com.luk3rr.mind.core.backup.ByteSource {
            override val name = "mind-colecoes-2026-12-01.zip"

            override suspend fun read(buffer: ByteArray) = -1

            override fun close() = Unit
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.openBackup(core: ScriptedCore) {
        setContent {
            AttachBack()
            com.luk3rr.mind.ui.app.MindApp(
                { core },
                "/data",
                { NOW },
                { 0 },
                saveBackup = { _, write ->
                    write(
                        object : com.luk3rr.mind.core.backup.ByteSink {
                            override suspend fun write(bytes: ByteArray, length: Int) = Unit
                        },
                    )
                    true
                },
                chooseBackup = chooser,
            )
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
        onNodeWithTag("collections-backup").performClick()
        waitForIdle()
    }

    @Test
    fun theCollectionsAreExportedToAFileOfTheirOwn() = runComposeUiTest {
        val data = collections()
        openBackup(core(data))
        onNodeWithTag("collections-export").performClick()
        waitForIdle()
        onNodeWithText("Backup das coleções salvo.").assertIsDisplayed()
        assertEquals(listOf("export"), data.imports)
    }

    @Test
    fun anImportIsExaminedAndOnlyReplacesWhatIsHereAfterConfirming() = runComposeUiTest {
        val data = collections()
        openBackup(core(data))
        onNodeWithTag("collections-import").performClick()
        waitForIdle()
        onNodeWithText("Substituir as coleções?").assertIsDisplayed()
        onNodeWithTag("collections-import-origin").assertIsDisplayed()
        assertEquals(listOf("prepare"), data.imports)
        assertEquals(2, data.rows.size)
        onNodeWithTag("collections-import-confirm").performClick()
        waitForIdle()
        assertEquals(listOf("prepare", "confirm"), data.imports)
        onNodeWithText("Coleções importadas.", substring = true).assertIsDisplayed()
        assertEquals(listOf("Importada"), data.rows.map { it.name })
    }

    @Test
    fun cancellingAnImportChangesNothing() = runComposeUiTest {
        val data = collections()
        openBackup(core(data))
        onNodeWithTag("collections-import").performClick()
        waitForIdle()
        onNodeWithTag("collections-import-cancel").performClick()
        waitForIdle()
        assertEquals(listOf("prepare", "cancel"), data.imports)
        assertEquals(2, data.rows.size)
    }

    @Test
    fun escClosesTheBackupOfTheCollectionsAndThePreviewOfAnImport() = runComposeUiTest {
        openBackup(core())
        onNodeWithTag("collections-import").performClick()
        waitForIdle()
        escCloses("collections-import-cancel")
        // Giving up the preview goes back to the dialog of the backup, which the next Esc closes.
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag("collections-backup-close").fetchSemanticsNodes().isNotEmpty()
        }
        escCloses("collections-backup-close")
    }

    @Test
    fun aBackupThatIsRefusedSaysWhy() = runComposeUiTest {
        val data = collections().also { it.refuseBackup = "Este arquivo não é um backup de coleções." }
        openBackup(core(data))
        onNodeWithTag("collections-import").performClick()
        waitForIdle()
        onNodeWithTag("collections-error").assertIsDisplayed()
        assertEquals(2, data.rows.size)
    }

    @Test
    fun aCollectionThatArrivesFromAnotherDeviceAppearsWithTheListOpen() = runComposeUiTest {
        val data = collections()
        val sync = ScriptedSync(status())
        val core = core(data)
        setContent {
            com.luk3rr.mind.ui.app.MindApp({ core }, "/data", { NOW }, { 0 }, openSync = { _, _ -> sync })
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
        onAllNodesWithTag("collection-c3").assertCountEquals(0)

        data.rows += ScriptedCollection("c3", "Residência", mutableSetOf(3))
        kotlinx.coroutines.runBlocking {
            sync.changes.emit(com.luk3rr.mind.core.sync.DataChanged("collections", null, setOf("collection"), null))
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag("collection-c3").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag("collection-c3").assertIsDisplayed()
    }

    @Test
    fun aCollectionAnswersToTheRightButton() = runComposeUiTest {
        openFolder(core(collections()))
        onNodeWithTag("collection-c1").performMouseInput { rightClick() }
        waitForIdle()
        onNodeWithTag("collection-rename-c1").performClick()
        onNodeWithTag("collection-name").assertExists()
    }
}
