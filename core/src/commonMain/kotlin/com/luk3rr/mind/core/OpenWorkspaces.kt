/*
 * Filename: OpenWorkspaces.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val NOT_OPEN = "Abra o workspace antes de usar os itens."
private const val NOT_CLAIMED = "A gravação ainda não foi liberada nesta pasta."
private const val NEWER_DATABASE = "Este banco de dados foi criado por uma versão mais nova do MIND."
private const val OLDER_DATABASE =
    "Este banco de dados é de uma versão anterior do MIND; ele é atualizado quando a gravação está liberada."

/** A workspace that is open; [writable] says whether its connection may write. */
internal class Opened(var name: String, val store: WorkspaceStore, val writable: Boolean, val folder: String = "") {
    fun session(workspaceId: Int) = WorkspaceSession(workspaceId, name, readOnly = !writable)
}

/**
 * The databases the core keeps open: `app.db` and the workspaces, each with the migrations checked. A file with a
 * migration id the app does not know, or lacking a known one, is refused without being changed.
 */
@Suppress("TooManyFunctions") // one small function per way a workspace is opened, used or swapped
internal class OpenWorkspaces(
    private val factory: StoreFactory,
    private val dataDir: String,
    private val known: KnownMigrations,
    /** The instant recorded with a migration that is applied. */
    private val appliedAt: () -> String = { "" },
) {
    private var app: AppStore? = null
    private val open = mutableMapOf<Int, Opened>()
    private val swaps = mutableMapOf<Int, Mutex>()

    operator fun get(workspaceId: Int): Opened? = open[workspaceId]

    /** `app.db`, read-only, opened on first use; throws when the file cannot be opened. */
    suspend fun appStore(): AppStore = app ?: factory.openApp(dataDir).also { app = it }

    /** Runs a use case over `app.db`, answering `OPEN_FAILED` when the file cannot be opened. */
    suspend fun <T> withApp(block: suspend (AppStore) -> Result<T>): Result<T> = try {
        block(app ?: factory.openApp(dataDir).also { app = it })
    } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
        fail(ErrorCode.OPEN_FAILED, "Não foi possível abrir o banco do app: ${error.message}")
    }

    /** Null when the ids are exactly the known ones; otherwise the failure to answer. */
    fun migrationProblem(applied: List<String>, expected: List<String>) = when {
        applied.any { it !in expected } -> fail(ErrorCode.ARCHIVE_INCOMPATIBLE, NEWER_DATABASE)
        expected.any { it !in applied } -> fail(ErrorCode.ARCHIVE_INCOMPATIBLE, OLDER_DATABASE)
        else -> null
    }

    val knownWorkspace: List<String> get() = known.workspace

    fun appMigrationProblem(applied: List<String>) = migrationProblem(applied, known.app)

    /** Whether a database lacks migrations and has none the app does not know, so it can be brought up to date. */
    private fun isOlder(applied: List<String>, expected: List<String>) =
        applied.all { it in expected } && expected.any { it !in applied }

    /** Applies what an older `app.db` lacks; only for a folder the app may write. */
    suspend fun upgradeApp() {
        if (!isOlder(appStore().appliedMigrations(), known.app)) return
        app?.close()
        app = null
        factory.migrate(dataDir, null, appliedAt())
    }

    /** Opens the workspace database, closing the one it replaces, and keeps it only when its migrations are known. */
    suspend fun openChecked(
        row: WorkspaceRow,
        writable: Boolean,
        waitForSwap: Boolean = true,
    ): Result<WorkspaceSession> = if (waitForSwap) swapping(row.id) { reopen(row, writable) } else reopen(row, writable)

    private suspend fun reopen(row: WorkspaceRow, writable: Boolean): Result<WorkspaceSession> {
        open.remove(row.id)?.store?.close()
        if (writable) upgradeWorkspace(row.folder)
        val workspace =
            if (writable) {
                factory.openWritableWorkspace(dataDir, row.folder)
            } else {
                factory.openWorkspace(dataDir, row.folder)
            }
        val problem = migrationProblem(workspace.appliedMigrations(), known.workspace)
        if (problem == null) {
            val opened = Opened(row.name, workspace, writable, row.folder)
            open[row.id] = opened
            return Result.Ok(opened.session(row.id))
        }
        workspace.close()
        return problem
    }

    /** Applies what a workspace of an older version lacks, in place, before it is opened for writing. */
    suspend fun upgradeWorkspace(folder: String) {
        if (isOlderWorkspace(folder)) factory.migrate(dataDir, folder, appliedAt())
    }

    /** Whether the workspace on disk is of an older version, so that it must be written before it can be read. */
    suspend fun isOlderWorkspace(folder: String): Boolean {
        val current = factory.openWorkspace(dataDir, folder)
        return try {
            isOlder(current.appliedMigrations(), known.workspace)
        } finally {
            current.close()
        }
    }

    /** Runs a use case that only reads; the workspace must be open. */
    suspend fun <T> reading(workspaceId: Int, block: suspend (WorkspaceStore) -> Result<T>): Result<T> {
        val store = open[workspaceId]?.store ?: return fail(ErrorCode.WORKSPACE_NOT_FOUND, NOT_OPEN)
        return block(store)
    }

    /**
     * Runs a use case that writes. A session that is read-only (the folder has no marker) refuses with
     * `VALIDATION_ERROR` and nothing is opened for writing; a failure while writing becomes `OPEN_FAILED`.
     */
    suspend fun <T> writing(workspaceId: Int, block: suspend (WritableWorkspaceStore) -> Result<T>): Result<T> {
        val opened = open[workspaceId] ?: return fail(ErrorCode.WORKSPACE_NOT_FOUND, NOT_OPEN)
        val store = opened.store as? WritableWorkspaceStore ?: return fail(ErrorCode.VALIDATION_ERROR, NOT_CLAIMED)
        return try {
            block(store)
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            fail(ErrorCode.OPEN_FAILED, "Não foi possível gravar: ${error.message}")
        }
    }

    /**
     * Runs [block] while a synchronization replaces the database of the workspace or exchanges its changes: opening
     * it waits until the block ends, so nothing replaces the file or the connection meanwhile.
     */
    suspend fun <T> swapping(workspaceId: Int, block: suspend () -> T): T =
        swaps.getOrPut(workspaceId) { Mutex() }.withLock { block() }

    /**
     * Runs [block] over a writable connection to the workspace of [row]: the open one, or one opened for it and
     * closed afterwards. `null`, without running it, when this app cannot write that database.
     */
    suspend fun <T> withWritable(row: WorkspaceRow, block: suspend (WritableWorkspaceStore) -> T): T? =
        swapping(row.id) {
            (open[row.id]?.store as? WritableWorkspaceStore)?.let { return@swapping block(it) }
            if (!factory.workspaceExists(dataDir, row.folder)) return@swapping null
            upgradeWorkspace(row.folder)
            val store = factory.openWritableWorkspace(dataDir, row.folder)
            try {
                if (migrationProblem(store.appliedMigrations(), known.workspace) == null) block(store) else null
            } finally {
                store.close()
            }
        }

    /** The folder of an open workspace, or `null` when it is not open. */
    fun folderOf(workspaceId: Int): String? = open[workspaceId]?.folder

    /** The workspace was renamed: the session that is open shows the new name. */
    fun rename(workspaceId: Int, name: String) {
        open[workspaceId]?.name = name
    }

    /** The workspace was deleted: its connection is closed and forgotten. */
    fun drop(workspaceId: Int) {
        open.remove(workspaceId)?.store?.close()
    }

    fun close() {
        open.values.forEach { it.store.close() }
        open.clear()
        app?.close()
        app = null
    }
}
