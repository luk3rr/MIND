/*
 * Filename: TestSupport.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.AppWriter
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.study.MemoryWorkspace
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlin.test.assertIs

/** 2026-03-10T15:00:00.000Z. */
internal const val TEST_NOW = 1_773_154_800_000L
private const val MARKER = "mind-kmp-data v1\n"
private val KNOWN = KnownMigrations(app = listOf("a0"), workspace = emptyList())

/** The registry and the folders of a data folder, kept in memory; a failure leaves everything as it was. */
internal class MemoryApp {
    private val settings = mutableMapOf<String, String>()
    val rows = mutableListOf(WorkspaceRow(1, "One", "one", "2026-01-01T00:00:00.000Z"))
    val keys = mutableMapOf(1 to "one")
    val folders = mutableSetOf("one")
    var failInsert = false
    var failFolder = false
    var folderStays = false
    private var nextId = 2

    val store = object : AppWritableStore {
        override suspend fun workspaces() = rows.sortedBy { keys.getValue(it.id) }

        override suspend fun nameKeyTaken(key: String, exceptId: Int?) =
            keys.any { (id, other) -> other == key && id != exceptId }

        override suspend fun appliedMigrations() = listOf("a0")

        override suspend fun settingValues(): Map<String, String> = settings.toMap()

        override suspend fun <T> write(block: AppWriter.() -> T): T {
            val savedRows = rows.toList()
            val savedKeys = keys.toMap()
            val savedNext = nextId
            return try {
                Writer().block()
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                rows.clear()
                rows += savedRows
                keys.clear()
                keys += savedKeys
                nextId = savedNext
                throw error
            }
        }

        override fun close() = Unit
    }

    private inner class Writer : AppWriter {
        override fun saveSetting(key: String, value: String) {
            settings[key] = value
        }

        override fun insertWorkspace(name: String, nameKey: String, folder: String, createdAt: String): Int {
            check(!failInsert) { "the registry is locked" }
            val id = nextId++
            rows += WorkspaceRow(id, name, folder, createdAt)
            keys[id] = nameKey
            return id
        }

        override fun archiveWorkspace(id: Int, at: String?) {
            rows.replaceAll { if (it.id == id) it.copy(archivedAt = at) else it }
        }

        override fun renameWorkspace(id: Int, name: String, nameKey: String) {
            rows.replaceAll { if (it.id == id) it.copy(name = name) else it }
            keys[id] = nameKey
        }

        override fun deleteWorkspace(id: Int) {
            rows.removeAll { it.id == id }
            keys.remove(id)
        }
    }
}

/** A data folder that holds one workspace kept in memory and already marked as the app's own copy. */
internal class Memory(val workspace: MemoryWorkspace, val app: MemoryApp = MemoryApp()) : StoreFactory {
    override suspend fun openApp(dataDir: String): AppStore = app.store

    override suspend fun openWritableApp(dataDir: String): AppWritableStore = app.store

    override suspend fun createWorkspaceFolder(dataDir: String, folder: String, createdAt: String) {
        check(!app.failFolder) { "the disk is full" }
        app.folders += folder
    }

    override suspend fun deleteWorkspaceFolder(dataDir: String, folder: String): Boolean {
        if (app.folderStays) return false
        return app.folders.remove(folder)
    }

    override suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore = workspace

    override suspend fun openWritableWorkspace(dataDir: String, folder: String): WritableWorkspaceStore = workspace

    var marker: String? = MARKER

    override suspend fun folderMarkerText(dataDir: String): String? = marker

    override suspend fun writeFolderMarker(dataDir: String, text: String) = Unit

    override suspend fun workspaceExists(dataDir: String, folder: String) = true

    override suspend fun writerLockText(dataDir: String): String? = null

    override fun processAlive(pid: Int) = false
}

/** A core over the in-memory workspace, with the clock where the test wants it. */
internal suspend fun openCore(
    workspace: MemoryWorkspace,
    ids: IdSource = RandomIds,
    app: MemoryApp = MemoryApp(),
    normalizer: TextNormalizer = TextNormalizer.None,
    factory: Memory = Memory(workspace, app),
    nowMs: () -> Long = { TEST_NOW },
) = DefaultCoreApi(factory, "/data", KNOWN, ids = ids, normalizer = normalizer, nowMs = nowMs).also {
    assertIs<Result.Ok<*>>(it.openWorkspace(1))
}

/** The data of a successful answer; the test fails when it was a failure. */
internal fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data
