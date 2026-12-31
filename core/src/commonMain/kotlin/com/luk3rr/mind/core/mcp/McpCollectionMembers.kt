/*
 * Filename: McpCollectionMembers.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.collections.CollectionView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceInfo
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Puts a workspace in a collection or takes it out; [dry] only says what would happen. */
private suspend fun McpToolKit.member(input: CollectionMember, present: Boolean, dry: Boolean): Result<JsonElement> {
    val view = when (val loaded = writableCollections()) {
        is Result.Fail -> return loaded
        is Result.Ok -> loaded.data
    }
    val collection = when (val found = view.named(input.collectionUid, input.collection)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    return withWorkspace(input.workspaceId) { workspace ->
        val changed = if (dry) {
            Result.Ok((workspace.id in collection.workspaceIds) != present)
        } else {
            core.collections.setLink(workspace.id, collection.uid, present)
        }
        changed.map {
            buildJsonObject {
                put("collection", collectionRef(collection))
                put("workspaceId", workspace.id)
                put("inCollection", present)
                put("changed", it)
            }
        }
    }
}

internal fun McpToolKit.memberTool(name: String, description: String, present: Boolean): McpTool = McpTool(
    name,
    description,
    schemaOf(WORKSPACE, *COLLECTION_ARGS),
    writes = true,
    preview = { args ->
        decode<CollectionMember>(args) { input -> member(input, present, dry = true).map { dryRunOf(name, it) } }
    },
) { args -> decode<CollectionMember>(args) { member(it, present, dry = false) } }

/** The collection `create_workspace` was asked to put the new workspace in; `null` when it was not asked. */
private suspend fun McpToolKit.destination(named: String?): Result<CollectionView?> {
    if (named == null) return Result.Ok(null)
    return when (val view = writableCollections()) {
        is Result.Fail -> view
        is Result.Ok -> view.data.namedEither(named)
    }
}

/**
 * The workspace just created, put in [collection]. It exists by then, so a failure to put it in is part of the answer
 * and not a refusal of the call.
 */
private suspend fun McpToolKit.created(workspace: WorkspaceInfo, collection: CollectionView?): JsonElement {
    val json = json.encodeToJsonElement(WorkspaceInfo.serializer(), workspace) as JsonObject
    if (collection == null) return json
    return when (val linked = core.collections.setLink(workspace.id, collection.uid, true)) {
        is Result.Ok -> JsonObject(json + ("collections" to JsonArray(listOf(collectionRef(collection)))))

        is Result.Fail -> JsonObject(
            json + (
                "collectionError" to JsonPrimitive(
                    "The workspace was created but not put in the collection: ${linked.error.message} " +
                        "Use add_workspace_to_collection.",
                )
                ),
        )
    }
}

internal fun McpToolKit.createWorkspaceTool(): McpTool = McpTool(
    "create_workspace",
    "Create an empty workspace, optionally already in a collection that exists. The name must not be in use " +
        "(archived workspaces count). Answers it.",
    schemaOf(
        Arg("name", STR, "Up to 80 characters"),
        Arg("collection", STR, "Name or uid of an existing collection to put it in", false),
    ),
    writes = true,
    preview = { args ->
        decode<WorkspaceNewIn>(args) { input ->
            when (val found = destination(input.collection)) {
                is Result.Fail -> found

                is Result.Ok -> core.workspaces.checkName(input.name).map { name ->
                    dryRunOf(
                        "create_workspace",
                        buildJsonObject {
                            put("name", name)
                            found.data?.let { put("collections", JsonArray(listOf(collectionRef(it)))) }
                        },
                    )
                }
            }
        }
    },
) { args ->
    decode<WorkspaceNewIn>(args) { input ->
        when (val found = destination(input.collection)) {
            is Result.Fail -> found

            is Result.Ok -> core.workspaces.create(WorkspaceCreateInput(input.name))
                .map { created(it, found.data) }
        }
    }
}
