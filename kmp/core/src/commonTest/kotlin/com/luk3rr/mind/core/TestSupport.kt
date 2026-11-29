/*
 * Filename: TestSupport.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlin.test.assertIs

/** 2026-03-10T15:00:00.000Z. */
internal const val TEST_NOW = 1_773_154_800_000L
private const val MARKER = "mind-kmp-data v1\n"
private val KNOWN = KnownMigrations(app = listOf("a0"), workspace = emptyList())

/** A data folder that holds one workspace kept in memory and already marked as the app's own copy. */
internal class Memory(val workspace: MemoryWorkspace) : StoreFactory {
    override suspend fun openApp(dataDir: String): AppStore = object : AppStore {
        override suspend fun workspaces() = listOf(WorkspaceRow(1, "One", "one", "2026-01-01T00:00:00.000Z"))

        override suspend fun appliedMigrations() = listOf("a0")

        override fun close() = Unit
    }

    override suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore = workspace

    override suspend fun openWritableWorkspace(dataDir: String, folder: String): WritableWorkspaceStore = workspace

    override suspend fun folderMarkerText(dataDir: String): String = MARKER

    override suspend fun writeFolderMarker(dataDir: String, text: String) = Unit

    override suspend fun workspaceExists(dataDir: String, folder: String) = true

    override suspend fun writerLockText(dataDir: String): String? = null

    override fun processAlive(pid: Int) = false
}

/** A core over the in-memory workspace, with the clock where the test wants it. */
internal suspend fun openCore(
    workspace: MemoryWorkspace,
    ids: IdSource = RandomIds,
    nowMs: () -> Long = { TEST_NOW },
) = DefaultCoreApi(Memory(workspace), "/data", KNOWN, ids = ids, nowMs = nowMs).also {
    assertIs<Result.Ok<*>>(it.openWorkspace(1))
}

/** The data of a successful answer; the test fails when it was a failure. */
internal fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data
