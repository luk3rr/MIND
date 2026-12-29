/*
 * Filename: McpMaterialTools.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialRenameInput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.library.MaterialFilter
import com.luk3rr.mind.core.library.filteredBy
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
internal data class MaterialsQuery(
    val workspaceId: Int,
    val limit: Int? = null,
    val offset: Int = 0,
    val tags: List<String> = emptyList(),
)

@Serializable
internal data class MaterialName(val workspaceId: Int, val materialId: Int, val title: String)

internal suspend fun McpToolKit.materials(workspaceId: Int): Result<MaterialList> {
    val session = core.openWorkspace(workspaceId)
    if (session is Result.Fail) return session
    return core.library.list(WorkspaceOnlyInput(workspaceId))
}

@Serializable
internal data class MaterialMove(val workspaceId: Int, val materialId: Int, val toWorkspaceId: Int)

private suspend fun McpToolKit.listMaterials(query: MaterialsQuery): Result<JsonElement> =
    materials(query.workspaceId).map { listed ->
        val found = listed.materials.filteredBy(MaterialFilter(query.tags.map { it.trim() }.toSet()))
        val page = found.drop(query.offset.coerceAtLeast(0)).let { rest ->
            query.limit?.let { rest.take(it.coerceAtLeast(1)) } ?: rest
        }
        buildJsonObject {
            put("total", found.size)
            put("materials", json.encodeToJsonElement(ListSerializer(MaterialView.serializer()), page))
            put("tags", json.encodeToJsonElement(ListSerializer(String.serializer()), listed.tags))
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
        "The materials of a workspace with status and tags. Optional paging and a filter by tags (all must hold).",
        schemaOf(
            WORKSPACE,
            Arg("limit", INT, "Most materials (default all)", false),
            Arg("offset", INT, "Materials to skip", false),
            Arg("tags", ARR, "Only those with all these tags", false, LIST_OF_TEXT),
        ),
        writes = false,
    ) { args -> decode<MaterialsQuery>(args) { listMaterials(it) } },
)

internal fun McpToolKit.materialRenameTools(): List<McpTool> = listOf(
    McpTool(
        "rename_material",
        "Rename a material.",
        schemaOf(WORKSPACE, Arg("materialId", INT, "The material"), Arg("title", STR, "Its new name")),
        writes = true,
        preview = { args -> decode<MaterialName>(args) { renameMaterial(it, true) } },
    ) { args -> decode<MaterialName>(args) { renameMaterial(it, false) } },
)
