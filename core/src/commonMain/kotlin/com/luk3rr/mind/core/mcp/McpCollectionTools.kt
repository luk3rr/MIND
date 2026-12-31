/*
 * Filename: McpCollectionTools.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.collections.CollectionView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
internal data class CollectionsQuery(val includeArchived: Boolean = false)

@Serializable
internal data class CollectionNew(val name: String)

@Serializable
internal data class CollectionNewName(
    val name: String,
    val collectionUid: String? = null,
    val collection: String? = null,
)

@Serializable
internal data class CollectionMember(
    val workspaceId: Int,
    val collectionUid: String? = null,
    val collection: String? = null,
)

@Serializable
internal data class WorkspaceNewIn(val name: String, val collection: String? = null)

internal val COLLECTION_ARGS = arrayOf(
    Arg("collectionUid", STR, "The collection (see list_collections)", false),
    Arg("collection", STR, "Or its name, when you do not have its uid", false),
)

private suspend fun McpToolKit.collectionsJson(query: CollectionsQuery): Result<JsonElement> {
    val view = when (val loaded = core.collections.load()) {
        is Result.Fail -> return loaded
        is Result.Ok -> loaded.data
    }
    val list = when (val found = workspaces()) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    val shown = (if (query.includeArchived) list.all() else list.workspaces).associateBy { it.id }
    val uids = view.collections.flatMapTo(mutableSetOf()) { it.workspaceIds }
        .filter { it in shown }
        .associateWith { core.collections.workspaceUid(it) }
    return Result.Ok(
        buildJsonObject {
            put(
                "collections",
                JsonArray(
                    view.collections.map { collection ->
                        val members = collection.workspaceIds.mapNotNull(shown::get)
                        JsonObject(
                            collectionRef(collection) + mapOf(
                                "workspaces" to JsonArray(members.map { memberJson(it, uids[it.id]) }),
                                "notOnThisDevice" to JsonPrimitive(collection.absent),
                            ),
                        )
                    },
                ),
            )
        },
    )
}

private fun memberJson(workspace: WorkspaceInfo, uid: String?): JsonObject = buildJsonObject {
    put("id", workspace.id)
    put("name", workspace.name)
    uid?.let { put("uid", it) }
    workspace.archivedAt?.let { put("archivedAt", it) }
}

internal fun McpToolKit.collectionReadTools(): List<McpTool> = listOf(
    McpTool(
        "list_collections",
        "The collections (named groups of workspaces) with the workspaces of each (id, name, uid). A workspace may " +
            "be in several or none. notOnThisDevice counts members this device does not have. includeArchived also " +
            "lists archived workspaces.",
        schemaOf(Arg("includeArchived", BOOL, "Default false", false)),
        writes = false,
    ) { args -> decode<CollectionsQuery>(args) { collectionsJson(it) } },
)

private fun McpToolKit.createCollectionTool(): McpTool = McpTool(
    "create_collection",
    "Create an empty collection. The name must not be in use. Answers it (uid, name).",
    schemaOf(Arg("name", STR, "Up to 80 characters")),
    writes = true,
    preview = { args ->
        decode<CollectionNew>(args) { input ->
            when (val view = writableCollections()) {
                is Result.Fail -> view

                is Result.Ok -> view.data.checkedName(input.name).map { name ->
                    dryRunOf("create_collection", buildJsonObject { put("name", name) })
                }
            }
        }
    },
) { args ->
    decode<CollectionNew>(args) { input ->
        when (val view = core.collections.create(input.name)) {
            is Result.Fail -> view

            is Result.Ok -> view.data.collections.first { it.name.equals(input.name.trim(), true) }
                .let { Result.Ok(collectionRef(it)) }
        }
    }
}

/** The collection a rename names and its new name, both accepted by the rules. */
private suspend fun McpToolKit.renaming(input: CollectionNewName): Result<Pair<CollectionView, String>> =
    when (val view = writableCollections()) {
        is Result.Fail -> view

        is Result.Ok -> when (val found = view.data.named(input.collectionUid, input.collection)) {
            is Result.Fail -> found
            is Result.Ok -> view.data.checkedName(input.name, found.data.uid).map { found.data to it }
        }
    }

private fun McpToolKit.renameCollectionTool(): McpTool {
    fun renamed(collection: CollectionView, name: String): JsonElement = collectionRef(collection.copy(name = name))
    return McpTool(
        "rename_collection",
        "Rename a collection; its workspaces stay. Answers it (uid, name).",
        schemaOf(Arg("name", STR, "The new name, up to 80 characters"), *COLLECTION_ARGS),
        writes = true,
        preview = { args ->
            decode<CollectionNewName>(args) { input ->
                renaming(input).map { (found, name) -> dryRunOf("rename_collection", renamed(found, name)) }
            }
        },
    ) { args ->
        decode<CollectionNewName>(args) { input ->
            when (val checked = renaming(input)) {
                is Result.Fail -> checked

                is Result.Ok -> core.collections.rename(checked.data.first.uid, checked.data.second)
                    .map { renamed(checked.data.first, checked.data.second) }
            }
        }
    }
}

internal fun McpToolKit.collectionWriteTools(): List<McpTool> = listOf(
    createCollectionTool(),
    renameCollectionTool(),
    memberTool(
        "add_workspace_to_collection",
        "Put a workspace in a collection, besides the ones it is in. Doing it twice changes nothing ('changed' false).",
        present = true,
    ),
    memberTool(
        "remove_workspace_from_collection",
        "Take a workspace out of a collection; the workspace and its other collections stay. When it is not in it, " +
            "changes nothing ('changed' false).",
        present = false,
    ),
)
