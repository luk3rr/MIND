/*
 * Filename: FolderLibraryTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.FolderApi
import com.luk3rr.mind.core.LibraryApi
import com.luk3rr.mind.core.contract.FolderChoice
import com.luk3rr.mind.core.contract.FolderCreateInput
import com.luk3rr.mind.core.contract.FolderDeleteInput
import com.luk3rr.mind.core.contract.FolderRenameInput
import com.luk3rr.mind.core.contract.FolderView
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialMoveInput
import com.luk3rr.mind.core.contract.MaterialTagsInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SearchInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val WS = 1

/** The folders and tags of the materials, through the library of the app over a copy of a fictional workspace. */
@Suppress("TooManyFunctions") // one test per behaviour
class FolderLibraryTest {
    /** What a test works with: the library and the folders of an open copy of the workspace. */
    private class Open(val replay: ScenarioReplay) {
        val api: LibraryApi = replay.core.library
        val folders: FolderApi = replay.core.folders

        suspend fun all(): MaterialList = (api.list(WorkspaceOnlyInput(WS)) as Result.Ok).data

        suspend fun folder(name: String): FolderView =
            assertIs<Result.Ok<FolderView>>(folders.create(FolderCreateInput(WS, name))).data
    }

    private fun library(block: suspend Open.() -> Unit) = runBlocking {
        val replay = ScenarioReplay(copyFixtureDataDir("library", "study"), "study")
        replay.start()
        try {
            Open(replay).block()
        } finally {
            replay.close()
        }
    }

    private fun problem(result: Result<*>) = assertIs<Result.Fail>(result).error.message

    @Test
    fun aFolderIsMadeWithATrimmedNameAndNeverTwiceWithOneName() = library {
        assertEquals("Site", folder("  Site  ").name)
        assertEquals("Já existe uma pasta com esse nome.", problem(folders.create(FolderCreateInput(WS, "SITE"))))
        assertTrue(problem(folders.create(FolderCreateInput(WS, "   "))).contains("vazio"))
        assertTrue(problem(folders.create(FolderCreateInput(WS, "x".repeat(81)))).contains("80"))
        assertEquals(listOf("Site"), all().folders.map { it.name })
    }

    @Test
    fun aFolderIsRenamedEvenOnlyInCaseButNotOntoAnother() = library {
        val site = folder("Site")
        folder("Notes")
        assertEquals(
            "SITE",
            assertIs<Result.Ok<FolderView>>(folders.rename(FolderRenameInput(WS, site.id, "SITE"))).data.name,
        )
        assertEquals(
            "Já existe uma pasta com esse nome.",
            problem(folders.rename(FolderRenameInput(WS, site.id, "notes"))),
        )
        assertEquals(listOf("Notes", "SITE"), all().folders.map { it.name })
    }

    @Test
    fun materialsMoveIntoAFolderAndTheCountsFollow() = library {
        val before = all()
        val ids = before.materials.take(2).map { it.id }
        val site = folder("Site")
        val moved = assertIs<Result.Ok<MaterialList>>(folders.move(MaterialMoveInput(WS, ids, site.id))).data
        assertEquals(ids.toSet(), moved.materials.filter { it.folderId == site.id }.map { it.id }.toSet())
        assertEquals(2, moved.folders.single().materialCount)
        assertEquals(before.materials.size, moved.materials.size)
        val out = assertIs<Result.Ok<MaterialList>>(folders.move(MaterialMoveInput(WS, ids.take(1)))).data
        assertEquals(1, out.folders.single().materialCount)
    }

    @Test
    fun aNewFolderIsMadeAndFilledInOneStepOrNotAtAll() = library {
        val ids = all().materials.take(2).map { it.id }
        val moved = assertIs<Result.Ok<MaterialList>>(
            folders.move(MaterialMoveInput(WS, ids, newFolderName = "Site")),
        ).data
        assertEquals(listOf("Site" to 2), moved.folders.map { it.name to it.materialCount })
        val refused = folders.move(MaterialMoveInput(WS, ids, newFolderName = "site"))
        assertEquals("Já existe uma pasta com esse nome.", problem(refused))
        assertEquals(1, all().folders.size)
        assertTrue(problem(folders.move(MaterialMoveInput(WS, listOf(9999)))).isNotEmpty())
        assertTrue(problem(folders.move(MaterialMoveInput(WS, ids, folderId = 9999))).contains("não existe"))
    }

    @Test
    fun deletingAFolderSendsItsMaterialsBackToNoFolderAndKeepsTheirTags() = library {
        val ids = all().materials.take(2).map { it.id }
        val site = folder("Site")
        folders.move(MaterialMoveInput(WS, ids, site.id))
        folders.changeTags(MaterialTagsInput(WS, ids, add = listOf("exam")))
        assertIs<Result.Ok<*>>(folders.delete(FolderDeleteInput(WS, site.id)))
        val after = all()
        assertEquals(emptyList(), after.folders)
        assertEquals(emptyList(), after.materials.mapNotNull { it.folderId })
        assertEquals(ids.size, after.materials.count { it.tags == listOf("exam") })
        assertTrue(problem(folders.delete(FolderDeleteInput(WS, site.id))).contains("não existe"))
        folder("Site")
    }

    @Test
    fun tagsAreAddedOnceWithoutRegardToCaseAndKeepTheSpellingInUse() = library {
        val (one, two) = all().materials.take(2).map { it.id }
        folders.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf("Exam", "exam", " list ")))
        assertEquals(listOf("Exam", "list"), all().materials.first { it.id == one }.tags)
        val again = assertIs<Result.Ok<MaterialList>>(
            folders.changeTags(MaterialTagsInput(WS, listOf(two), add = listOf("EXAM"))),
        ).data
        assertEquals(listOf("Exam"), again.materials.first { it.id == two }.tags)
        assertEquals(listOf("Exam", "list"), again.tags)
    }

    @Test
    fun aTagTakenAwayLeavesTheListWhenNoMaterialHasItAndComesBack() = library {
        val one = all().materials.first().id
        folders.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf("exam")))
        val removed = assertIs<Result.Ok<MaterialList>>(
            folders.changeTags(MaterialTagsInput(WS, listOf(one), remove = listOf("EXAM"))),
        ).data
        assertEquals(emptyList(), removed.tags)
        val back = assertIs<Result.Ok<MaterialList>>(
            folders.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf("Exam"))),
        ).data
        assertEquals(listOf("Exam"), back.materials.first { it.id == one }.tags)
    }

    @Test
    fun tagsHaveLimitsAndAFailedRequestChangesNothing() = library {
        val (one, two) = all().materials.take(2).map { it.id }
        assertTrue(problem(folders.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf(" ")))).isNotEmpty())
        assertTrue(
            problem(
                folders.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf("x".repeat(41)))),
            ).contains("40"),
        )
        folders.changeTags(MaterialTagsInput(WS, listOf(two), add = (1..30).map { "t$it" }))
        val refused = folders.changeTags(MaterialTagsInput(WS, listOf(one, two), add = listOf("extra")))
        assertTrue(problem(refused).contains("30"))
        assertEquals(emptyList(), all().materials.first { it.id == one }.tags)
    }

    @Test
    fun theSearchHonoursTheFolderAndTheTags() = library {
        val all = api.search(SearchInput(WS, "a"))
        val hits = assertIs<Result.Ok<com.luk3rr.mind.core.contract.SearchOutput>>(all).data.hits
        assertTrue(
            hits.map {
                it.materialId
            }.toSet().size >= 2,
            "the fictional workspace has the word in two materials",
        )
        val target = hits.first().materialId
        val site = folder("Site")
        folders.move(MaterialMoveInput(WS, listOf(target), site.id))
        folders.changeTags(MaterialTagsInput(WS, listOf(target), add = listOf("exam")))
        suspend fun found(input: SearchInput) =
            assertIs<Result.Ok<com.luk3rr.mind.core.contract.SearchOutput>>(api.search(input))
                .data.hits.map { it.materialId }.toSet()
        assertEquals(setOf(target), found(SearchInput(WS, "a", folder = FolderChoice(site.id))))
        assertEquals(setOf(target), found(SearchInput(WS, "a", tags = listOf("EXAM"))))
        assertEquals(emptySet(), found(SearchInput(WS, "a", folder = FolderChoice(site.id), tags = listOf("other"))))
        assertTrue(target !in found(SearchInput(WS, "a", folder = FolderChoice(none = true))))
    }

    @Test
    fun aFolderDeletedAwayFromTheAppIsReadAsNoFolder() = library {
        val ids = all().materials.take(1).map { it.id }
        val site = folder("Site")
        folders.move(MaterialMoveInput(WS, ids, site.id))
        replay.close()
        val database = java.io.File(replay.dir, "workspaces/study/workspace.db")
        database.runSql("UPDATE material_folder SET deleted_at = '2026-03-10T15:00:00.000Z'")
        val again = ScenarioReplay(replay.dir, "study")
        again.start()
        try {
            val seen = again.core.library.list(WorkspaceOnlyInput(WS))
            assertEquals(emptyList(), (seen as Result.Ok).data.materials.mapNotNull { it.folderId })
        } finally {
            again.close()
        }
    }

    @Test
    fun aDeletedMaterialTakesItsTagsOutOfTheList() = library {
        val one = all().materials.first().id
        folders.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf("exam")))
        api.delete(com.luk3rr.mind.core.contract.MaterialIdInput(WS, one))
        assertEquals(emptyList(), all().tags)
    }
}
