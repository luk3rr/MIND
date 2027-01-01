/*
 * Filename: McpMaterialTools.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialReadInput
import com.luk3rr.mind.core.contract.MaterialRenameInput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.library.MaterialFilter
import com.luk3rr.mind.core.library.filteredBy
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val MATERIAL_STATUSES = listOf("queued", "importing", "indexed", "failed")

@Serializable
internal data class MaterialsQuery(
    val workspaceId: Int,
    val limit: Int? = null,
    val offset: Int = 0,
    val tags: List<String> = emptyList(),
    val status: String? = null,
    val read: Boolean? = null,
)

@Serializable
internal data class MaterialRead(val workspaceId: Int, val materialId: Int, val read: Boolean)

@Serializable
internal data class MaterialName(val workspaceId: Int, val materialId: Int, val title: String)

internal suspend fun McpToolKit.materials(workspaceId: Int): Result<MaterialList> {
    val session = core.openWorkspace(workspaceId)
    if (session is Result.Fail) return session
    return core.library.list(WorkspaceOnlyInput(workspaceId))
}

@Serializable
internal data class MaterialMove(val workspaceId: Int, val materialId: Int, val toWorkspaceId: Int)

private suspend fun McpToolKit.listMaterials(query: MaterialsQuery): Result<JsonElement> {
    val statuses = query.status?.let { setOf(it.trim().lowercase()) }
    if (statuses != null && statuses.single() !in MATERIAL_STATUSES) {
        return invalid("status: use one of ${MATERIAL_STATUSES.joinToString()}.")
    }
    val listed = when (val all = materials(query.workspaceId)) {
        is Result.Fail -> return all
        is Result.Ok -> all.data
    }
    val dates = when (val marked = core.metrics.readDates(query.workspaceId)) {
        is Result.Fail -> return marked
        is Result.Ok -> marked.data
    }
    return Result.Ok(
        listed.let { _ ->
            val found = listed.materials.filteredBy(MaterialFilter(query.tags.map { it.trim() }.toSet()))
                .filter { statuses == null || it.status in statuses }
                .filter { query.read == null || it.read == query.read }
            val page = found.drop(query.offset.coerceAtLeast(0)).let { rest ->
                query.limit?.let { rest.take(it.coerceAtLeast(1)) } ?: rest
            }
            buildJsonObject {
                put("total", found.size)
                put(
                    "materials",
                    JsonArray(
                        page.map { view ->
                            val plain = json.encodeToJsonElement(MaterialView.serializer(), view) as JsonObject
                            JsonObject(plain + ("readAt" to JsonPrimitive(dates[view.id])))
                        },
                    ),
                )
                put("tags", json.encodeToJsonElement(ListSerializer(String.serializer()), listed.tags))
            }
        },
    )
}

private suspend fun McpToolKit.markMaterialRead(input: MaterialRead, dry: Boolean): Result<JsonElement> {
    val listed = when (val found = materials(input.workspaceId)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data.materials
    }
    val material = listed.firstOrNull { it.id == input.materialId }
        ?: return invalid("materialId: there is no material ${input.materialId} in this workspace.")
    if (material.kind != "pdf") return invalid("materialId: only a PDF can be marked as read.")
    val marked = if (dry) {
        Result.Ok(material.copy(read = input.read))
    } else {
        core.library.setRead(MaterialReadInput(input.workspaceId, input.materialId, input.read))
    }
    return marked.map { view ->
        buildJsonObject {
            if (dry) put("dryRun", true)
            put("material", json.encodeToJsonElement(MaterialView.serializer(), view))
        }
    }
}

private suspend fun McpToolKit.renameMaterial(input: MaterialName, dry: Boolean): Result<JsonElement> {
    val listed = when (val found = materials(input.workspaceId)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data.materials
    }
    val material = listed.firstOrNull { it.id == input.materialId }
        ?: return invalid("materialId: there is no material ${input.materialId} in this workspace.")
    val title = input.title.trim()
    if (title.isEmpty()) return invalid("title: give a name.")
    val renamed = if (dry) {
        Result.Ok(material.copy(title = title))
    } else {
        core.library.rename(MaterialRenameInput(input.workspaceId, input.materialId, title))
    }
    return renamed.map { view ->
        buildJsonObject {
            if (dry) put("dryRun", true)
            put("material", json.encodeToJsonElement(MaterialView.serializer(), view))
        }
    }
}

internal fun McpToolKit.materialListTools(): List<McpTool> = listOf(
    McpTool(
        "list_materials",
        "The materials of a workspace with status, tags, whether a PDF was read (read, the app's own state, not " +
            "a tag) and when (readAt). pageCount is null while status is queued or importing. Optional paging and " +
            "filters by tags (all must hold), status and read.",
        schemaOf(
            WORKSPACE,
            Arg("limit", INT, "Most materials (default all)", false),
            Arg("offset", INT, "Materials to skip", false),
            Arg("tags", ARR, "Only those with all these tags", false, LIST_OF_TEXT),
            Arg("status", STR, "Only this import status: ${MATERIAL_STATUSES.joinToString()}", false),
            Arg("read", BOOL, "Only those marked as read, or only the others", false),
        ),
        writes = false,
    ) { args -> decode<MaterialsQuery>(args) { listMaterials(it) } },
)

internal fun McpToolKit.materialRenameTools(): List<McpTool> = listOf(
    McpTool(
        "mark_material_read",
        "Mark a PDF material as read, or as not read (read: false).",
        schemaOf(
            WORKSPACE,
            Arg("materialId", INT, "The material"),
            Arg("read", BOOL, "true marks it as read, false as not read"),
        ),
        writes = true,
        preview = { args -> decode<MaterialRead>(args) { markMaterialRead(it, true) } },
    ) { args -> decode<MaterialRead>(args) { markMaterialRead(it, false) } },
    McpTool(
        "rename_material",
        "Rename a material.",
        schemaOf(WORKSPACE, Arg("materialId", INT, "The material"), Arg("title", STR, "Its new name")),
        writes = true,
        preview = { args -> decode<MaterialName>(args) { renameMaterial(it, true) } },
    ) { args -> decode<MaterialName>(args) { renameMaterial(it, false) } },
)
