/*
 * Filename: OriginalFilesTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.LibraryApiImpl
import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.generation.GenerationFactory
import com.luk3rr.mind.core.generation.GenerationRows
import com.luk3rr.mind.core.generation.material
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class OriginalFilesTest {
    private val rows = GenerationRows().apply {
        materials[1] = material(1)
        materials[2] = material(2)
    }
    private val opened = mutableListOf<String>()
    private var accepts = true

    private suspend fun library(opener: FileOpener?): LibraryApiImpl {
        val factory = GenerationFactory(Memory(MemoryWorkspace()), rows)
        val stores = OpenWorkspaces(factory, "/data", KnownMigrations(listOf("a0"), emptyList()))
        assertIs<Result.Ok<*>>(stores.openChecked(WorkspaceRow(1, "One", "one", "2026-01-01T00:00:00.000Z"), true))
        val resolve: suspend (Int, String) -> String? = { _, stored ->
            stored.takeIf { it == "files/1/m.txt" }?.let { "/data/workspaces/one/$it" }
        }
        val covers = MaterialCovers(stores, resolve, null) { null }
        return LibraryApiImpl(stores, OriginalFiles(stores, resolve, opener), covers) { _, _ -> }
    }

    private suspend fun open(library: LibraryApiImpl, id: Int): Result<*> = library.openOriginal(MaterialIdInput(1, id))

    private fun Result<*>.code() = assertIs<Result.Fail>(this).error.code

    @Test
    fun theFileOfTheMaterialGoesToTheOpenerOfTheSystem() = runTest {
        val library = library {
            opened += it
            accepts
        }
        assertTrue(library.opensOriginals)
        assertIs<Result.Ok<*>>(open(library, 1))
        assertEquals(1, opened.size)
        assertTrue(opened.single().endsWith("files/1/m.txt"))
        accepts = false
        assertEquals(ErrorCode.OPEN_FAILED, open(library, 1).code())
    }

    @Test
    fun anUnknownMaterialAndAMissingFileAreToldApart() = runTest {
        val library = library { true }
        assertEquals(ErrorCode.MATERIAL_NOT_FOUND, open(library, 9).code())
        assertEquals(ErrorCode.FILE_MISSING, open(library, 2).code())
    }

    @Test
    fun withoutAnOpenerNothingIsOpened() = runTest {
        val library = library(null)
        assertFalse(library.opensOriginals)
        assertEquals(ErrorCode.OPEN_FAILED, open(library, 1).code())
    }
}
