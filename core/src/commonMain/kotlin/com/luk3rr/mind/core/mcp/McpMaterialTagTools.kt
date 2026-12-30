/*
 * Filename: McpMaterialTagTools.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.MaterialTagsInput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.library.MAX_TAG
import com.luk3rr.mind.core.library.MAX_TAGS
import com.luk3rr.mind.core.listing.NaturalOrder
import com.luk3rr.mind.core.text.capitalTag
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val TAG_LIST = JsonObject(mapOf("items" to JsonObject(mapOf("type" to jsonString("string")))))
private val ID_LIST = JsonObject(mapOf("items" to JsonObject(mapOf("type" to jsonString("integer")))))

private fun jsonString(text: String) = kotlinx.serialization.json.JsonPrimitive(text)

@Serializable
internal data class MaterialTagsSet(val workspaceId: Int, val materialId: Int, val tags: List<String>)

@Serializable
internal data class MaterialTagsChange(val workspaceId: Int, val tags: List<String>, val materialIds: List<Int>? = null)

/** What one material is to have added and taken away. */
private class TagPlan(val material: MaterialView, val add: List<String>, val remove: List<String>) {
    /** The tags it ends with, as the service keeps them. */
    val result: List<String>
        get() {
            val gone = (remove + add).map { it.lowercase() }.toSet()
            return (material.tags.filter { it.lowercase() !in gone } + add).sortedWith(NaturalOrder)
        }
}

private fun cleaned(tags: List<String>): List<String> =
    tags.map(::capitalTag).filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

/** Why the plans cannot all be applied, or `null` when they can. */
private fun McpToolKit.refusal(plans: List<TagPlan>): Result.Fail? {
    val long = plans.flatMap { it.add }.firstOrNull { it.length > MAX_TAG }
    val crowded = plans.firstOrNull { it.add.isNotEmpty() && it.result.size > MAX_TAGS }
    return when {
        long != null -> invalid("tags: '$long' is longer than $MAX_TAG characters.")
        crowded != null -> invalid("tags: material ${crowded.material.id} would have more than $MAX_TAGS tags.")
        else -> null
    }
}

/** Applies the plans, the materials with the same change in one call; answers the first failure. */
private suspend fun McpToolKit.write(workspaceId: Int, plans: List<TagPlan>): Result.Fail? = plans
    .filter { it.add.isNotEmpty() || it.remove.isNotEmpty() }
    .groupBy { it.add to it.remove }
    .entries
    .firstNotNullOfOrNull { (change, same) ->
        val input = MaterialTagsInput(workspaceId, same.map { it.material.id }, change.first, change.second)
        core.tags.changeTags(input) as? Result.Fail
    }

/**
 * Plans a change of tags over the materials named, or all of the workspace, and applies it unless [dry]; all or
 * nothing. Answers the materials as they are (or would be) left.
 */
private suspend fun McpToolKit.retag(
    workspaceId: Int,
    materialIds: List<Int>?,
    dry: Boolean,
    plan: (MaterialView) -> TagPlan,
): Result<JsonElement> {
    val opened = core.openWorkspace(workspaceId)
    if (opened is Result.Fail) return opened
    val list = when (val listed = core.library.list(WorkspaceOnlyInput(workspaceId))) {
        is Result.Fail -> return listed
        is Result.Ok -> listed.data.materials
    }
    val byId = list.associateBy { it.id }
    val wanted = materialIds?.distinct() ?: list.map { it.id }
    val missing = wanted.firstOrNull { it !in byId }
    if (missing != null) return invalid("materialIds: there is no material $missing in this workspace.")
    val plans = wanted.map { plan(byId.getValue(it)) }
    val refused = refusal(plans) ?: if (dry) null else write(workspaceId, plans)
    if (refused != null) return refused
    val after = plans.map { it.material.copy(tags = it.result) }
    return Result.Ok(
        buildJsonObject {
            if (dry) put("dryRun", true)
            put("materials", json.encodeToJsonElement(ListSerializer(MaterialView.serializer()), after))
        },
    )
}

private inline fun <reified I : Any> McpToolKit.tagTool(
    name: String,
    description: String,
    schema: JsonObject,
    crossinline call: suspend (I, Boolean) -> Result<JsonElement>,
): McpTool = McpTool(
    name,
    description,
    schema,
    writes = true,
    preview = { args -> decode<I>(args) { call(it, true) } },
) { args -> decode<I>(args) { call(it, false) } }

private const val TAGS_NOTE = "Tags are kept in capitals. Answers the materials as they are left."
private val MATERIAL_IDS =
    Arg("materialIds", ARR, "The materials; default all of the workspace", false, ID_LIST)

internal fun McpToolKit.materialTagTools(): List<McpTool> = listOf(
    tagTool<MaterialTagsSet>(
        "set_material_tags",
        "Set the whole list of tags of a material ([] takes them all away). $TAGS_NOTE",
        schemaOf(
            WORKSPACE,
            Arg("materialId", INT, "The material"),
            Arg("tags", ARR, "The whole new list", true, TAG_LIST),
        ),
    ) { input, dry ->
        val tags = cleaned(input.tags)
        val keys = tags.map { it.lowercase() }.toSet()
        retag(input.workspaceId, listOf(input.materialId), dry) { material ->
            TagPlan(material, tags, material.tags.filter { it.lowercase() !in keys })
        }
    },
    tagTool<MaterialTagsChange>(
        "add_material_tags",
        "Add tags to some materials, or to all of the workspace. $TAGS_NOTE",
        schemaOf(WORKSPACE, Arg("tags", ARR, "Tags to add", true, TAG_LIST), MATERIAL_IDS),
    ) { input, dry ->
        val tags = cleaned(input.tags)
        if (tags.isEmpty()) return@tagTool invalid("tags: give at least one tag.")
        retag(input.workspaceId, input.materialIds, dry) { TagPlan(it, tags, emptyList()) }
    },
    tagTool<MaterialTagsChange>(
        "remove_material_tags",
        "Take tags away from some materials, or from all of the workspace. $TAGS_NOTE",
        schemaOf(WORKSPACE, Arg("tags", ARR, "Tags to remove", true, TAG_LIST), MATERIAL_IDS),
    ) { input, dry ->
        val tags = cleaned(input.tags)
        if (tags.isEmpty()) return@tagTool invalid("tags: give at least one tag.")
        val keys = tags.map { it.lowercase() }.toSet()
        retag(input.workspaceId, input.materialIds, dry) { material ->
            TagPlan(material, emptyList(), material.tags.filter { it.lowercase() in keys })
        }
    },
)
