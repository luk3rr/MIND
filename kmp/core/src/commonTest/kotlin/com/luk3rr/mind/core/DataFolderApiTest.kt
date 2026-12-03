/*
 * Filename: DataFolderApiTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The registry of [Memory] in a folder that is empty until the app creates its database there. */
private class FolderFactory(memory: Memory = Memory(MemoryWorkspace())) : StoreFactory by memory {
    var empty = true
    var failure: String? = null
    val steps = mutableListOf<String>()

    override suspend fun folderIsEmpty(dataDir: String) = empty

    override suspend fun createAppDatabase(dataDir: String, createdAt: String) {
        failure?.let { error(it) }
        steps += "database $createdAt"
        empty = false
    }

    override suspend fun writeFolderMarker(dataDir: String, text: String) {
        steps += "marker"
    }
}

class DataFolderApiTest {
    private val factory = FolderFactory()

    private fun folder() = DefaultCoreApi(
        factory,
        "/data",
        KnownMigrations(app = listOf("a0"), workspace = emptyList()),
    ) { TEST_NOW }.dataFolder

    @Test
    fun anEmptyFolderGetsItsDatabaseAndThenTheMarkOfTheApp() = runTest {
        val folder = folder()
        assertTrue(folder.isEmpty())

        assertIs<Result.Ok<*>>(folder.start())
        assertEquals(listOf("database 2026-03-10T15:00:00.000Z", "marker"), factory.steps)
    }

    @Test
    fun aFolderWithSomethingInItIsLeftAlone() = runTest {
        factory.empty = false

        val refused = assertIs<Result.Fail>(folder().start())
        assertEquals(ErrorCode.VALIDATION_ERROR, refused.error.code)
        assertEquals(emptyList(), factory.steps)
    }

    @Test
    fun aFolderThatCannotBePreparedIsNotMarked() = runTest {
        factory.failure = "no permission"

        val failed = assertIs<Result.Fail>(folder().start())
        assertEquals(ErrorCode.OPEN_FAILED, failed.error.code)
        assertEquals("Não foi possível preparar a pasta: no permission", failed.error.message)
        assertEquals(emptyList(), factory.steps)
    }

    @Test
    fun aCoreThatCannotStartFoldersSaysTheFolderIsNotEmpty() = runTest {
        assertEquals(false, NoDataFolder.isEmpty())
        assertIs<Result.Fail>(NoDataFolder.start())
    }
}
