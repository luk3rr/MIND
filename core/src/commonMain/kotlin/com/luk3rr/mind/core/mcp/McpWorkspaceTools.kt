/*
 * Filename: McpWorkspaceTools.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceList
import com.luk3rr.mind.core.contract.WorkspaceRenameInput
import com.luk3rr.mind.core.contract.fail
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
internal data class WorkspacesQuery(val includeArchived: Boolean = false)

@Serializable
internal data class WorkspaceNewName(val workspaceId: Int, val name: String)

@Serializable
internal data class WorkspaceRef(val workspaceId: Int)

/** A tool of the registry of workspaces; its dry run is [check], which changes nothing. */
private inline fun <reified I : Any> McpToolKit.registryTool(
    name: String,
    description: String,
    schema: JsonObject,
    crossinline check: suspend (I) -> Result<JsonElement>,
    crossinline call: suspend (I) -> Result<WorkspaceInfo>,
): McpTool = McpTool(
    name,
    description,
    schema,
    writes = true,
    preview = { args ->
        decode<I>(args) { input ->
            check(input).map { wouldReturn ->
                buildJsonObject {
                    put("dryRun", true)
                    put("tool", name)
                    put("wouldReturn", wouldReturn)
                }
            }
        }
    },
) { args -> decode<I>(args) { input -> call(input).map { workspaceJson(it) } } }

private fun McpToolKit.workspaceJson(workspace: WorkspaceInfo): JsonElement =
    json.encodeToJsonElement(WorkspaceInfo.serializer(), workspace)

internal suspend fun McpToolKit.workspaces(): Result<WorkspaceList> = core.listWorkspaces()

/** Runs [use] on the workspace [id], in use or archived. */
internal suspend fun McpToolKit.withWorkspace(
    id: Int,
    use: suspend (WorkspaceInfo) -> Result<JsonElement>,
): Result<JsonElement> = when (val list = workspaces()) {
    is Result.Fail -> list

    is Result.Ok -> list.data.all().firstOrNull { it.id == id }?.let { use(it) }
        ?: fail(ErrorCode.WORKSPACE_NOT_FOUND, "workspaceId: there is no workspace $id.")
}

private suspend fun McpToolKit.checkMark(id: Int, archiving: Boolean): Result<JsonElement> = withWorkspace(id) {
    when {
        archiving && it.archivedAt != null -> invalid("workspaceId: this workspace is already archived.")
        !archiving && it.archivedAt == null -> invalid("workspaceId: this workspace is not archived.")
        else -> Result.Ok(workspaceJson(it))
    }
}

internal fun McpToolKit.workspaceReadTools(): List<McpTool> = listOf(
    McpTool(
        "list_workspaces",
        "List the workspaces of the data folder, each with the collections it is in. With includeArchived, also " +
            "the archived ones, in 'archived'.",
        schemaOf(Arg("includeArchived", BOOL, "Default false", false)),
        writes = false,
    ) { args ->
        decode<WorkspacesQuery>(args) { query ->
            val collections = core.collections.load()
            workspaces().map { list ->
                fun shown(workspace: WorkspaceInfo): JsonElement {
                    val json = workspaceJson(workspace) as JsonObject
                    val view = (collections as? Result.Ok)?.data ?: return json
                    return JsonObject(json + ("collections" to view.refsOf(workspace.id)))
                }
                buildJsonObject {
                    put("workspaces", JsonArray(list.workspaces.map(::shown)))
                    if (query.includeArchived) put("archived", JsonArray(list.archived.map(::shown)))
                    // The workspaces are still listed when the collections cannot be read.
                    if (collections is Result.Fail) put("collectionsUnavailable", collections.error.message)
                }
            }
        }
    },
)

internal fun McpToolKit.workspaceWriteTools(): List<McpTool> = listOf(
    createWorkspaceTool(),
    registryTool<WorkspaceNewName>(
        "rename_workspace",
        "Rename a workspace; the new name syncs to the other devices. Answers the workspace.",
        schemaOf(WORKSPACE, Arg("name", STR, "Up to 80 characters")),
        check = { input ->
            core.workspaces.checkName(input.name, input.workspaceId).map { name ->
                buildJsonObject {
                    put("id", input.workspaceId)
                    put("name", name)
                }
            }
        },
    ) { core.workspaces.rename(WorkspaceRenameInput(it.workspaceId, it.name)) },
    registryTool<WorkspaceRef>(
        "archive_workspace",
        "Archive a workspace: it leaves the lists, keeping materials, cards, history and links; nothing is removed. " +
            "It syncs to the other devices. restore_workspace brings it back.",
        schemaOf(WORKSPACE),
        check = { checkMark(it.workspaceId, archiving = true) },
    ) { core.workspaces.archive(it.workspaceId) },
    registryTool<WorkspaceRef>(
        "restore_workspace",
        "Bring an archived workspace back to the lists (see list_workspaces with includeArchived).",
        schemaOf(WORKSPACE),
        check = { checkMark(it.workspaceId, archiving = false) },
    ) { core.workspaces.restore(it.workspaceId) },
)
