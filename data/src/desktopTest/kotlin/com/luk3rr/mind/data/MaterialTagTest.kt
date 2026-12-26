/*
 * Filename: MaterialTagTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.LibraryApi
import com.luk3rr.mind.core.MaterialTagApi
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialTagsInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SearchInput
import com.luk3rr.mind.core.contract.SearchOutput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val WS = 1

/** The tags of the materials, through the library of the app over a copy of a fictional workspace. */
class MaterialTagTest {
    /** What a test works with: the library and the tags of an open copy of the workspace. */
    private class Open(replay: ScenarioReplay) {
        val api: LibraryApi = replay.core.library
        val materialTags: MaterialTagApi = replay.core.tags

        suspend fun all(): MaterialList = (api.list(WorkspaceOnlyInput(WS)) as Result.Ok).data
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
    fun tagsAreAddedOnceWithoutRegardToCaseAndKeepTheSpellingInUse() = library {
        val (one, two) = all().materials.take(2).map { it.id }
        materialTags.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf("Exam", "exam", " list ")))
        assertEquals(listOf("Exam", "list"), all().materials.first { it.id == one }.tags)
        val again = assertIs<Result.Ok<MaterialList>>(
            materialTags.changeTags(MaterialTagsInput(WS, listOf(two), add = listOf("EXAM"))),
        ).data
        assertEquals(listOf("Exam"), again.materials.first { it.id == two }.tags)
        assertEquals(listOf("Exam", "list"), again.tags)
    }

    @Test
    fun aTagTakenAwayLeavesTheListWhenNoMaterialHasItAndComesBack() = library {
        val one = all().materials.first().id
        materialTags.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf("exam")))
        val removed = assertIs<Result.Ok<MaterialList>>(
            materialTags.changeTags(MaterialTagsInput(WS, listOf(one), remove = listOf("EXAM"))),
        ).data
        assertEquals(emptyList(), removed.tags)
        val back = assertIs<Result.Ok<MaterialList>>(
            materialTags.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf("Exam"))),
        ).data
        assertEquals(listOf("Exam"), back.materials.first { it.id == one }.tags)
    }

    @Test
    fun tagsHaveLimitsAndAFailedRequestChangesNothing() = library {
        val (one, two) = all().materials.take(2).map { it.id }
        assertTrue(problem(materialTags.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf(" ")))).isNotEmpty())
        assertTrue(
            problem(
                materialTags.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf("x".repeat(41)))),
            ).contains("40"),
        )
        materialTags.changeTags(MaterialTagsInput(WS, listOf(two), add = (1..30).map { "t$it" }))
        val refused = materialTags.changeTags(MaterialTagsInput(WS, listOf(one, two), add = listOf("extra")))
        assertTrue(problem(refused).contains("30"))
        assertEquals(emptyList(), all().materials.first { it.id == one }.tags)
    }

    @Test
    fun theSearchHonoursTheTags() = library {
        val hits = assertIs<Result.Ok<SearchOutput>>(api.search(SearchInput(WS, "a"))).data.hits
        assertTrue(
            hits.map { it.materialId }.toSet().size >= 2,
            "the fictional workspace has the word in two materials",
        )
        val target = hits.first().materialId
        materialTags.changeTags(MaterialTagsInput(WS, listOf(target), add = listOf("exam")))
        suspend fun found(vararg tags: String) =
            assertIs<Result.Ok<SearchOutput>>(api.search(SearchInput(WS, "a", tags = tags.toList())))
                .data.hits.map { it.materialId }.toSet()
        assertEquals(setOf(target), found("EXAM"))
        assertEquals(emptySet(), found("exam", "other"))
    }

    @Test
    fun aDeletedMaterialTakesItsTagsOutOfTheList() = library {
        val one = all().materials.first().id
        materialTags.changeTags(MaterialTagsInput(WS, listOf(one), add = listOf("exam")))
        api.delete(com.luk3rr.mind.core.contract.MaterialIdInput(WS, one))
        assertEquals(emptyList(), all().tags)
    }
}
