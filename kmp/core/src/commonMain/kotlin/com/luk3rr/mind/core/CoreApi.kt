/*
 * Filename: CoreApi.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.contract.ItemList
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceList
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.ItemRow
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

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
}

private const val CATALOG_TEXT = 400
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
) : CoreApi,
    AutoCloseable {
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

    override suspend fun openWorkspace(workspaceId: Int): Result<WorkspaceSession> =
        open[workspaceId]?.let { (name, _) -> Result.Ok(WorkspaceSession(workspaceId, name, true)) }
            ?: withApp { store ->
                val row = store.workspaces().firstOrNull { it.id == workspaceId }
                when {
                    row == null -> fail(ErrorCode.WORKSPACE_NOT_FOUND, "Workspace não encontrado.")

                    !factory.workspaceExists(dataDir, row.folder) ->
                        fail(ErrorCode.WORKSPACE_NOT_FOUND, "A pasta do workspace não existe.")

                    else -> openChecked(row)
                }
            }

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
        return Result.Ok(ItemList(store.items().map(::toInfo)))
    }

    override fun close() {
        open.values.forEach { (_, store) -> store.close() }
        open.clear()
        app?.close()
        app = null
    }

    private fun toInfo(row: ItemRow): ItemInfo {
        val payload = parsePayload(row.payloadJson)
        val question = row.kind == "question"
        return ItemInfo(
            id = row.id,
            kind = row.kind,
            subtype = row.subtype,
            front = text(payload, if (question) "statement" else "front").take(CATALOG_TEXT),
            back = text(payload, if (question) "explanation" else "back").take(CATALOG_TEXT),
            status = row.status,
            topicId = row.topicId,
            topic = row.topic,
            materialId = row.materialId,
            material = row.material,
            edited = row.edited,
            createdAt = row.createdAt,
            origin = row.origin,
            sourceTitle = row.sourceTitle,
            sourcePage = row.sourcePage,
            hasPdf = row.hasPdf,
        )
    }

    private fun parsePayload(json: String): JsonObject = try {
        Json.parseToJsonElement(json).jsonObject
    } catch (@Suppress("SwallowedException") error: IllegalArgumentException) {
        JsonObject(emptyMap())
    }

    /** Like `String(payload[key] ?? "")`: text as is, other values as their JSON text. */
    private fun text(payload: JsonObject, key: String): String {
        val value = payload[key] ?: return ""
        return if (value is JsonPrimitive) value.contentOrNull ?: "" else value.toString()
    }
}
