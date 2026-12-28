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
private const val ALREADY_ARCHIVED = "Este workspace já está arquivado."
private const val NOT_ARCHIVED = "Este workspace não está arquivado."
private const val NOT_CLAIMED = "A gravação ainda não foi liberada nesta pasta."
private const val MAX_NAME_TRIES = 50

/** The keys of `meta` that carry the name and the archiving of a workspace to the other devices. */
internal const val WORKSPACE_NAME_KEY = "workspace.name"
internal const val WORKSPACE_ARCHIVED_KEY = "workspace.archivedAt"

private fun nameTaken() = fail(ErrorCode.VALIDATION_ERROR, NAME_TAKEN, listOf(FieldError("name", "Nome já em uso.")))

private fun refused(message: String) =
    fail(ErrorCode.VALIDATION_ERROR, message, listOf(FieldError("workspaceId", message)))

private fun WorkspaceRow.info() = WorkspaceInfo(id, name, createdAt, archivedAt)

private fun notFound(id: Int) = fail(ErrorCode.WORKSPACE_NOT_FOUND, "Não existe workspace com id $id.")

/**
 * Creating, renaming, archiving and deleting workspaces over `app.db` and the folders of the data folder. Two things
 * change at once (the registry and a folder), so a failure in between undoes what was done. Folders that are not in
 * the registry are left alone.
 */
@Suppress("TooManyFunctions") // one function per thing done with the registry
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
    suspend fun <T> changing(block: suspend (AppWritableStore) -> Result<T>): Result<T> {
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
            factory.migrate(dataDir, folder, createdAt)
            restartSynced(folder, named.name)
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
        // The copy that travels is written first: if it fails, nothing changed here either.
        stores.withWritable(current) { it.write { saveMeta(WORKSPACE_NAME_KEY, named.name) } }
        store.write { renameWorkspace(id, named.name, named.key) }
        stores.rename(id, named.name)
        return Result.Ok(current.copy(name = named.name).info())
    }

    override suspend fun checkName(name: String, id: Int?): Result<String> =
        when (val named = normalizeName(name, normalizer)) {
            is Result.Fail -> named

            is Result.Ok -> changing { store ->
                when {
                    id != null && store.workspaces().none { it.id == id } -> notFound(id)
                    store.nameKeyTaken(named.data.key, id) -> nameTaken()
                    else -> Result.Ok(named.data.name)
                }
            }
        }

    override suspend fun archive(id: Int): Result<WorkspaceInfo> = mark(id, Iso.format(clock()))

    override suspend fun restore(id: Int): Result<WorkspaceInfo> = mark(id, null)

    private suspend fun mark(id: Int, at: String?): Result<WorkspaceInfo> = changing { store ->
        val current = store.workspaces().firstOrNull { it.id == id } ?: return@changing notFound(id)
        when {
            at != null && current.archivedAt != null -> refused(ALREADY_ARCHIVED)

            at == null && current.archivedAt == null -> refused(NOT_ARCHIVED)

            else -> {
                stores.withWritable(current) { it.write { saveMeta(WORKSPACE_ARCHIVED_KEY, at.orEmpty()) } }
                store.write { archiveWorkspace(id, at) }
                Result.Ok(current.copy(archivedAt = at).info())
            }
        }
    }

    /**
     * Brings the registry up to the name and the archiving a synchronization left in [meta]. A workspace never
     * renamed nor archived has no such keys and stays as it is. A name another workspace of this device has is
     * shown numbered here, without changing what travels.
     *
     * It runs on the threads of the synchronization, so it uses a connection of its own: the one of the screens may
     * not be shared between threads.
     */
    suspend fun mirror(id: Int, meta: Map<String, String>) {
        if (WORKSPACE_NAME_KEY !in meta && WORKSPACE_ARCHIVED_KEY !in meta) return
        val store = factory.openWritableApp(dataDir)
        try {
            mirror(store, id, meta)
        } finally {
            store.close()
        }
    }

    private suspend fun mirror(store: AppWritableStore, id: Int, meta: Map<String, String>) {
        val current = store.workspaces().firstOrNull { it.id == id } ?: return
        val named = meta[WORKSPACE_NAME_KEY]
            ?.let { (normalizeName(it, normalizer) as? Result.Ok)?.data }
            ?.let { free(store, id, it) }
        if (named != null && named.name != current.name) {
            store.write { renameWorkspace(id, named.name, named.key) }
            stores.rename(id, named.name)
        }
        val archived = meta[WORKSPACE_ARCHIVED_KEY] ?: return
        val at = archived.ifEmpty { null }
        if (at != current.archivedAt) store.write { archiveWorkspace(id, at) }
    }

    private suspend fun free(store: AppWritableStore, id: Int, wanted: WorkspaceName): WorkspaceName? =
        (1..MAX_NAME_TRIES).asSequence()
            .map { if (it == 1) wanted.name else "${wanted.name} ($it)" }
            .mapNotNull { (normalizeName(it, normalizer) as? Result.Ok)?.data }
            .toList()
            .firstOrNull { !store.nameKeyTaken(it.key, id) }

    /** A workspace made from a backup has the name chosen now and is in use, whatever the backup said. */
    private suspend fun restartSynced(folder: String, name: String) {
        val store = factory.openWritableWorkspace(dataDir, folder)
        try {
            val meta = store.meta()
            if (WORKSPACE_NAME_KEY in meta || WORKSPACE_ARCHIVED_KEY in meta) {
                store.write {
                    saveMeta(WORKSPACE_NAME_KEY, name)
                    saveMeta(WORKSPACE_ARCHIVED_KEY, "")
                }
            }
        } finally {
            store.close()
        }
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
