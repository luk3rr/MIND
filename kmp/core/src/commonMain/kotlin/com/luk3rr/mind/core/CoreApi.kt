/*
 * Filename: CoreApi.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ItemList
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceList
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WRITER_ACTIVE
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WriterLock
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.core.study.ReviewOutcome
import com.luk3rr.mind.core.study.StudyService

/** What the person gets after opening a workspace. */
data class WorkspaceSession(val workspaceId: Int, val name: String, val readOnly: Boolean)

/** The use cases of the skeleton (the contract of the multiplatform core, in process). */
interface CoreApi {
    /** Mirrors `workspace:list`. */
    suspend fun listWorkspaces(): Result<WorkspaceList>

    /** Opens a workspace read-only after checking its migrations. */
    suspend fun openWorkspace(workspaceId: Int): Result<WorkspaceSession>

    /** Mirrors `items:list`; the workspace must be open. */
    suspend fun listItems(workspaceId: Int): Result<ItemList>

    /** Like `study:next` with `itemId`: one card with the preview of each rating; the workspace must be open. */
    suspend fun cardView(workspaceId: Int, itemId: Int): Result<CardView>

    /** What a rating would do to the card, computed but not saved; the workspace must be open. */
    suspend fun previewReview(workspaceId: Int, itemId: Int, rating: Rating): Result<ReviewOutcome>
}

private const val NOT_OPEN = "Abra o workspace antes de usar os itens."
private const val NEWER_DATABASE = "Este banco de dados foi criado por uma versão mais nova do MIND."
private const val OLDER_DATABASE =
    "Este banco de dados é de uma versão mais antiga do MIND; abra-o no MIND atual para atualizá-lo."

/**
 * The rules of the core over the stores. Databases are only read: a migration id the app does not
 * know, or a known one the database lacks, refuses the file without changing it.
 */
class DefaultCoreApi(
    private val factory: StoreFactory,
    private val dataDir: String,
    private val known: KnownMigrations,
    nowMs: () -> Long,
) : CoreApi,
    AutoCloseable {
    private val study = StudyService(nowMs)
    private val writer = WriterGuard(factory, dataDir)
    private var app: AppStore? = null
    private val open = mutableMapOf<Int, Pair<String, WorkspaceStore>>()

    private suspend fun appStore(): AppStore = app ?: factory.openApp(dataDir).also { app = it }

    /** Runs a use case over `app.db`, answering `OPEN_FAILED` when the file cannot be opened. */
    private suspend fun <T> withApp(block: suspend (AppStore) -> Result<T>): Result<T> = try {
        block(appStore())
    } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
        fail(ErrorCode.OPEN_FAILED, "Não foi possível abrir o banco do app: ${error.message}")
    }

    /** Null when the ids are exactly the known ones; otherwise the failure to answer. */
    private fun migrationProblem(applied: List<String>, expected: List<String>) = when {
        applied.any { it !in expected } -> fail(ErrorCode.ARCHIVE_INCOMPATIBLE, NEWER_DATABASE)
        expected.any { it !in applied } -> fail(ErrorCode.ARCHIVE_INCOMPATIBLE, OLDER_DATABASE)
        else -> null
    }

    override suspend fun listWorkspaces(): Result<WorkspaceList> = withApp { store ->
        migrationProblem(store.appliedMigrations(), known.app)
            ?: Result.Ok(WorkspaceList(store.workspaces().map { WorkspaceInfo(it.id, it.name, it.createdAt) }))
    }

    override suspend fun openWorkspace(workspaceId: Int): Result<WorkspaceSession> = writer.withWarnings(
        open[workspaceId]?.let { (name, _) -> Result.Ok(WorkspaceSession(workspaceId, name, true)) }
            ?: withApp { store ->
                val row = store.workspaces().firstOrNull { it.id == workspaceId }
                when {
                    row == null -> fail(ErrorCode.WORKSPACE_NOT_FOUND, "Workspace não encontrado.")

                    !factory.workspaceExists(dataDir, row.folder) ->
                        fail(ErrorCode.WORKSPACE_NOT_FOUND, "A pasta do workspace não existe.")

                    else -> openChecked(row)
                }
            },
    )

    /** Opens the workspace database and keeps it only when its migrations are the known ones. */
    private suspend fun openChecked(row: WorkspaceRow): Result<WorkspaceSession> {
        val workspace = factory.openWorkspace(dataDir, row.folder)
        val problem = migrationProblem(workspace.appliedMigrations(), known.workspace)
        if (problem == null) {
            open[row.id] = row.name to workspace
            return Result.Ok(WorkspaceSession(row.id, row.name, true))
        }
        workspace.close()
        return problem
    }

    override suspend fun listItems(workspaceId: Int): Result<ItemList> {
        val (_, store) =
            open[workspaceId]
                ?: return fail(ErrorCode.WORKSPACE_NOT_FOUND, "Abra o workspace antes de listar os itens.")
        return Result.Ok(ItemList(store.items().map(ItemCatalog::toInfo)))
    }

    override suspend fun cardView(workspaceId: Int, itemId: Int): Result<CardView> =
        withOpen(workspaceId) { study.cardView(it, itemId) }

    override suspend fun previewReview(workspaceId: Int, itemId: Int, rating: Rating): Result<ReviewOutcome> =
        withOpen(workspaceId) { study.previewReview(it, itemId, rating) }

    private suspend fun <T> withOpen(workspaceId: Int, block: suspend (WorkspaceStore) -> Result<T>): Result<T> {
        val (_, store) = open[workspaceId] ?: return fail(ErrorCode.WORKSPACE_NOT_FOUND, NOT_OPEN)
        return block(store)
    }

    override fun close() {
        open.values.forEach { (_, store) -> store.close() }
        open.clear()
        app?.close()
        app = null
    }
}

/** Decides whether another app may be writing the data folder, from the lock file it leaves there. */
private class WriterGuard(private val factory: StoreFactory, private val dataDir: String) {
    /** Adds `WRITER_ACTIVE` to a success when a valid lock names a process that is still running. */
    suspend fun withWarnings(result: Result<WorkspaceSession>): Result<WorkspaceSession> {
        if (result !is Result.Ok || !active()) return result
        return result.copy(warnings = result.warnings + WRITER_ACTIVE)
    }

    private suspend fun active(): Boolean {
        val lock = factory.writerLockText(dataDir)?.let(WriterLock::parse) ?: return false
        return factory.processAlive(lock.pid)
    }
}
