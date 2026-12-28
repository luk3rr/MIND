/*
 * Filename: sync/CoreWorkspaceCatalog.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.workspaces.WorkspaceRegistry

private const val MAX_NAME_TRIES = 50

/** The workspaces of the core, for synchronization: the registry of `app.db` and the stores the core keeps open. */
internal class CoreWorkspaceCatalog(
    private val factory: StoreFactory,
    private val dataDir: String,
    private val stores: OpenWorkspaces,
    private val registry: WorkspaceRegistry,
    /** Keeps the backup of a workspace about to be deleted and answers where it is; throws when it cannot. */
    private val keep: suspend (workspaceId: Int) -> String,
) : WorkspaceCatalog {
    private suspend fun rows(): List<WorkspaceRow> = factory.openApp(dataDir).use { it.workspaces() }

    override suspend fun list(): List<LocalWorkspace> = rows().map { LocalWorkspace(it.id, it.name, it.folder) }

    override suspend fun create(name: String): LocalWorkspace {
        for (attempt in 1..MAX_NAME_TRIES) {
            val tried = if (attempt == 1) name else "$name ($attempt)"
            val created = registry.create(WorkspaceCreateInput(tried))
            if (created is Result.Ok) {
                return list().first { it.id == created.data.id }
            }
        }
        throw SyncException(SyncErrorCode.FOLDER_NOT_CLAIMED, "A workspace could not be created for \"$name\".")
    }

    override suspend fun <T> exchanging(workspace: LocalWorkspace, block: (ChangeLog) -> T): T =
        stores.swapping(workspace.id) {
            val open = stores[workspace.id]?.store
            (open as? ExchangingStore)?.let { store -> mirrored(workspace, store.exchanging(block), open.meta()) }
                ?: opening(workspace, block)
        }

    /** A name or an archiving that just arrived is shown by the registry too. */
    private suspend fun <T> mirrored(workspace: LocalWorkspace, answer: T, meta: Map<String, String>): T {
        registry.mirror(workspace.id, meta)
        return answer
    }

    private suspend fun <T> opening(workspace: LocalWorkspace, block: (ChangeLog) -> T): T {
        stores.upgradeWorkspace(workspace.folder)
        val store = factory.openWritableWorkspace(dataDir, workspace.folder)
        return try {
            if (stores.migrationProblem(store.appliedMigrations(), stores.knownWorkspace) != null) {
                throw SyncException(SyncErrorCode.SCHEMA_NEWER, "O workspace foi criado por uma versão mais nova.")
            }
            val exchanging = checkNotNull(store as? ExchangingStore) { "this store cannot exchange changes" }
            mirrored(workspace, exchanging.exchanging(block), store.meta())
        } finally {
            store.close()
        }
    }

    override suspend fun delete(workspace: LocalWorkspace): String {
        val backup = keep(workspace.id)
        val deleted = registry.delete(WorkspaceDeleteInput(workspace.id))
        if (deleted is Result.Fail) throw SyncException(SyncErrorCode.SYNC_OFF, deleted.error.message)
        return backup
    }

    override suspend fun <T> closed(workspace: LocalWorkspace, block: suspend () -> T): T =
        stores.swapping(workspace.id) {
            val open = stores[workspace.id]
            stores.drop(workspace.id)
            try {
                block()
            } finally {
                if (open != null) {
                    rows().firstOrNull { it.id == workspace.id }
                        ?.let { stores.openChecked(it, open.writable, waitForSwap = false) }
                }
            }
        }
}
