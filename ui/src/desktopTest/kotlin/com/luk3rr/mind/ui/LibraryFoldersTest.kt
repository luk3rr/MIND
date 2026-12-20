/*
 * Filename: LibraryFoldersTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.luk3rr.mind.core.contract.FolderView
import com.luk3rr.mind.ui.app.PickedItem
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WIDE = 1800
private const val TALL = 1200

/** The folders and tags of the library: the panel, the filter, moving, tagging and the narrow layout. */
@Suppress("TooManyFunctions") // one test per thing the person does
@OptIn(ExperimentalTestApi::class)
class LibraryFoldersTest {
    private fun folderLibrary() = ScriptedLibrary(
        materials = mutableListOf(
            material(1, "Limites").copy(folderId = 10, tags = listOf("lista", "prova")),
            material(2, "Derivadas").copy(folderId = 10, tags = listOf("prova")),
            material(3, "Anotações soltas"),
        ),
    ).also { it.folders += listOf(FolderView(10, "Cálculo I", 0), FolderView(11, "Site", 0)) }

    private fun androidx.compose.ui.test.ComposeUiTest.open(
        library: ScriptedLibrary,
        readOnly: Boolean = false,
        width: Int = 1000,
    ): ScriptedFolders {
        val core = ScriptedCore(ScriptedStudy(cards(1)), readOnly = readOnly, library = library)
        show(core, width)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        return core.folders as ScriptedFolders
    }

    private fun androidx.compose.ui.test.ComposeUiTest.rows(vararg ids: Int) {
        listOf(1, 2, 3).forEach { id ->
            val node = onNodeWithTag("material-$id")
            if (id in ids) node.assertExists() else node.assertDoesNotExist()
        }
    }

    @Test
    fun thePanelCountsTheMaterialsAndChoosingAFolderNarrowsTheTable() = runComposeUiTest {
        open(folderLibrary())
        onNodeWithTag("folder-all").assertTextContains("3", substring = true)
        onNodeWithTag("folder-10").assertTextContains("2", substring = true)
        rows(1, 2, 3)
        onNodeWithTag("folder-10").performClick()
        waitForIdle()
        rows(1, 2)
        onNodeWithTag("filter-summary").assertTextContains("2 de 3 materiais", substring = true)
        onNodeWithTag("folder-none").performClick()
        waitForIdle()
        rows(3)
        onNodeWithTag("folder-all").performClick()
        waitForIdle()
        rows(1, 2, 3)
    }

    @Test
    fun severalTagsNarrowTheListToTheMaterialsThatHaveAllOfThem() = runComposeUiTest {
        open(folderLibrary())
        onNodeWithTag("filter-tag-1").performClick()
        waitForIdle()
        rows(1, 2)
        onNodeWithTag("filter-tag-0").performClick()
        waitForIdle()
        rows(1)
        onNodeWithTag("filter-clear").performClick()
        waitForIdle()
        rows(1, 2, 3)
    }

    @Test
    fun aFilterWithNoMaterialSaysSoAndCanBeCleared() = runComposeUiTest {
        open(folderLibrary())
        onNodeWithTag("folder-11").performClick()
        waitForIdle()
        onNodeWithTag("library-empty").assertTextContains("vazia", substring = true)
        onNodeWithTag("empty-clear").performClick()
        waitForIdle()
        rows(1, 2, 3)
    }

    @Test
    fun aFolderNameAlreadyTakenIsRefusedUnderTheFieldAndAnotherIsAccepted() = runComposeUiTest {
        val folders = open(folderLibrary())
        onNodeWithTag("folder-new").performClick()
        onNodeWithTag("folder-name").performTextReplacement("cálculo i")
        onNodeWithTag("folder-confirm").performClick()
        waitForIdle()
        onNodeWithTag("folder-error").assertTextContains("Já existe", substring = true)
        onNodeWithTag("folder-name").performTextReplacement("Provas")
        onNodeWithTag("folder-confirm").performClick()
        waitForIdle()
        assertTrue("create:Provas" in folders.calls)
        onNodeWithTag("folder-12").assertDoesNotExist()
        onNodeWithTag("folder-1").assertIsDisplayed()
    }

    @Test
    fun markedMaterialsAreMovedToAFolderAndToANewOne() = runComposeUiTest {
        val folders = open(folderLibrary())
        onNodeWithTag("selection-bar").assertDoesNotExist()
        onNodeWithTag("select-3").performClick()
        onNodeWithTag("selection-count").assertTextContains("1 material marcado")
        onNodeWithTag("selection-move").performClick()
        onNodeWithTag("move-folder-11").performClick()
        onNodeWithTag("move-confirm").performClick()
        waitForIdle()
        assertTrue("move:[3]:11:null" in folders.calls)
        onNodeWithTag("selection-bar").assertDoesNotExist()
        onNodeWithTag("folder-11").assertTextContains("1", substring = true)
        onNodeWithTag("select-2").performClick()
        onNodeWithTag("selection-move").performClick()
        onNodeWithTag("move-new").performClick()
        onNodeWithTag("folder-name").performTextReplacement("Lista 2")
        onNodeWithTag("move-confirm").performClick()
        waitForIdle()
        assertTrue("move:[2]:null:Lista 2" in folders.calls)
    }

    @Test
    fun tagsAreAddedToAMaterialFromItsMenu() = runDesktopComposeUiTest(WIDE, TALL) {
        val folders = open(folderLibrary(), width = WIDE)
        chooseFromMenu("more-material-3", "tags-menu-3")
        onNodeWithTag("material-new-tag").performTextReplacement("revisão")
        onNodeWithTag("material-add-tag").performClick()
        waitForIdle()
        assertTrue("tags:[3]:+[revisão]:-[]" in folders.calls)
        onNodeWithTag("tags-done").performClick()
        waitForIdle()
        onNodeWithTag("tags-3").assertTextContains("#revisão")
    }

    @Test
    fun deletingAFolderSendsItsMaterialsBackToNoFolder() = runComposeUiTest {
        val folders = open(folderLibrary())
        chooseFromMenu("folder-more-10", "folder-delete-10")
        onNodeWithTag("folder-delete-confirm").performClick()
        waitForIdle()
        assertEquals(listOf("delete:10"), folders.calls)
        onNodeWithTag("folder-10").assertDoesNotExist()
        onNodeWithTag("folder-none").assertTextContains("3", substring = true)
    }

    @Test
    fun aFileAddedWhileAFolderIsChosenGoesIntoIt() = runComposeUiTest {
        val library = folderLibrary()
        val core = ScriptedCore(ScriptedStudy(cards(1)), library = library, materials = ScriptedMaterials(library))
        show(core, pickFiles = { listOf(PickedItem("Aula 1.md") { "# T\ntexto".encodeToByteArray() }) })
        goTo(Section.BIBLIOTECA)
        onNodeWithTag("folder-10").performClick()
        onNodeWithTag("library-add").performClick()
        waitForIdle()
        assertTrue("move:[4]:10:null" in (core.folders as ScriptedFolders).calls)
        onNodeWithTag("folder-10").assertTextContains("3", substring = true)
    }

    @Test
    fun theSearchSaysWhereItLookedAndCanLookEverywhere() = runComposeUiTest {
        open(folderLibrary())
        onNodeWithTag("folder-10").performClick()
        onNodeWithTag("filter-tag-1").performClick()
        onNodeWithTag("library-query").performTextReplacement("limite")
        onNodeWithTag("library-search").performClick()
        waitForIdle()
        onNodeWithTag("search-summary").assertTextContains("só em pasta “Cálculo I” · tag #prova", substring = true)
        onNodeWithTag("search-everywhere").performClick()
        waitForIdle()
        onNodeWithTag("search-everywhere").assertDoesNotExist()
        onNodeWithTag("library-back").performClick()
        waitForIdle()
        rows(1, 2, 3)
    }

    @Test
    fun aDeviceThatOnlyReadsCannotMakeMoveOrTag() = runComposeUiTest {
        open(folderLibrary(), readOnly = true)
        onNodeWithTag("folder-10").assertIsDisplayed()
        onNodeWithTag("folder-new").assertDoesNotExist()
        onNodeWithTag("folder-more-10").assertDoesNotExist()
        onNodeWithTag("select-1").assertDoesNotExist()
    }

    @Test
    fun withLittleRoomTheFoldersOpenOverTheTableFromAButton() = runComposeUiTest {
        open(folderLibrary(), width = 600)
        onNodeWithTag("folder-panel").assertDoesNotExist()
        onNodeWithTag("folders-open").performClick()
        waitForIdle()
        onNodeWithTag("folder-10").performClick()
        waitForIdle()
        onNodeWithTag("folder-panel").assertDoesNotExist()
        onNodeWithTag("filter-summary").assertTextContains("2 de 3 materiais", substring = true)
    }
}
