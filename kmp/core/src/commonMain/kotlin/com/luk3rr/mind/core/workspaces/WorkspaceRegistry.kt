/*
 * Filename: workspaces/WorkspaceRegistry.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.workspaces

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.WorkspacesApi
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceRenameInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.time.TimeEngines

private const val NAME_TAKEN = "Já existe um workspace com esse nome."
private const val NOT_CLAIMED = "Esta pasta ainda não foi marcada como cópia do app novo."

private fun nameTaken() = fail(ErrorCode.VALIDATION_ERROR, NAME_TAKEN, listOf(FieldError("name", "Nome já em uso.")))

private fun notFound(id: Int) = fail(ErrorCode.WORKSPACE_NOT_FOUND, "Não existe workspace com id $id.")

/**
 * Creating, renaming and deleting workspaces over `app.db` and the folders of the data folder (`WorkspaceRegistry` of
 * the TypeScript core). Two things change at once (the registry and a folder), so a failure in between undoes what was
 * done. Folders that are not in the registry are left alone.
 */
internal class WorkspaceRegistry(
    private val factory: StoreFactory,
    private val dataDir: String,
    private val stores: OpenWorkspaces,
    private val timers: TimeEngines,
    private val clock: Clock,
    private val ids: IdSource,
    private val normalizer: TextNormalizer,
    /** Whether this data folder may be written: it is the app's own copy and no other app holds it. */
    private val writable: suspend () -> Boolean,
) : WorkspacesApi {
    private var app: AppWritableStore? = null

    private suspend fun registry(): AppWritableStore = app ?: factory.openWritableApp(dataDir).also { app = it }

    /** Runs a change of the registry once the folder is known to be the app's own; failures become `OPEN_FAILED`. */
    private suspend fun <T> changing(block: suspend (AppWritableStore) -> Result<T>): Result<T> {
        if (!writable()) return fail(ErrorCode.VALIDATION_ERROR, NOT_CLAIMED)
        return try {
            block(registry())
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            fail(ErrorCode.OPEN_FAILED, "Não foi possível gravar: ${error.message}")
        }
    }

    override suspend fun create(input: WorkspaceCreateInput): Result<WorkspaceInfo> =
        when (val named = normalizeName(input.name, normalizer)) {
            is Result.Fail -> named
            is Result.Ok -> changing { store -> create(store, named.data) }
        }

    private suspend fun create(store: AppWritableStore, named: WorkspaceName): Result<WorkspaceInfo> {
        if (store.nameKeyTaken(named.key, null)) return nameTaken()
        val folder = ids.newId().replace("-", "")
        val createdAt = Iso.format(clock())
        factory.createWorkspaceFolder(dataDir, folder, createdAt)
        val id =
            try {
                store.write { insertWorkspace(named.name, named.key, folder, createdAt) }
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                factory.deleteWorkspaceFolder(dataDir, folder)
                throw error
            }
        return Result.Ok(WorkspaceInfo(id, named.name, createdAt))
    }

    /** The row of a workspace, or `null` when there is none. */
    suspend fun find(id: Int): WorkspaceRow? = registry().workspaces().firstOrNull { it.id == id }

    /**
     * Makes a workspace whose folder [populate] fills (the import of a backup): the folder is made, filled and brought
     * to the current schema; any failure removes it, so nothing half-imported stays.
     */
    suspend fun createFrom(rawName: String, populate: suspend (root: String) -> Unit): Result<WorkspaceInfo> =
        when (val named = normalizeName(rawName, normalizer)) {
            is Result.Fail -> named
            is Result.Ok -> changing { store -> createFrom(store, named.data, populate) }
        }

    private suspend fun createFrom(
        store: AppWritableStore,
        named: WorkspaceName,
        populate: suspend (root: String) -> Unit,
    ): Result<WorkspaceInfo> {
        if (store.nameKeyTaken(named.key, null)) return nameTaken()
        val folder = ids.newId().replace("-", "")
        val createdAt = Iso.format(clock())
        try {
            factory.prepareWorkspaceFolder(dataDir, folder)
            populate("$dataDir/workspaces/$folder")
            factory.migrateWorkspaceFolder(dataDir, folder, createdAt)
            val id = store.write { insertWorkspace(named.name, named.key, folder, createdAt) }
            return Result.Ok(WorkspaceInfo(id, named.name, createdAt))
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            factory.deleteWorkspaceFolder(dataDir, folder)
            throw error
        }
    }

    override suspend fun rename(input: WorkspaceRenameInput): Result<WorkspaceInfo> =
        when (val named = normalizeName(input.name, normalizer)) {
            is Result.Fail -> named
            is Result.Ok -> changing { store -> rename(store, input.id, named.data) }
        }

    private suspend fun rename(store: AppWritableStore, id: Int, named: WorkspaceName): Result<WorkspaceInfo> {
        val current = store.workspaces().firstOrNull { it.id == id } ?: return notFound(id)
        if (store.nameKeyTaken(named.key, id)) return nameTaken()
        store.write { renameWorkspace(id, named.name, named.key) }
        stores.rename(id, named.name)
        return Result.Ok(WorkspaceInfo(id, named.name, current.createdAt))
    }

    override suspend fun delete(input: WorkspaceDeleteInput): Result<EmptyOutput> = changing { store ->
        val id = input.id
        val row = store.workspaces().firstOrNull { it.id == id } ?: return@changing notFound(id)
        store.write { deleteWorkspace(id) }
        stores.drop(id)
        timers.forget(id)
        factory.deleteWorkspaceFolder(dataDir, row.folder)
        Result.Ok(EmptyOutput())
    }

    fun close() {
        app?.close()
        app = null
    }
}
