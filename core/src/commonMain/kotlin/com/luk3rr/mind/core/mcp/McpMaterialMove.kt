/*
 * Filename: McpMaterialMove.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.MaterialSubjectInput
import com.luk3rr.mind.core.contract.MaterialTagsInput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SubjectSource
import com.luk3rr.mind.core.ingestion.MaterialFile
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A material being taken to another workspace: what it is and the file that goes. */
private class Moving(val material: MaterialView, val source: ImportSource, val linkedItems: Int)

/** Why the material cannot be moved as it is, or `null`. */
private fun unmovable(material: MaterialView): String? = when {
    material.kind == "url" -> "a web page cannot be moved; import its address in the other workspace."
    material.status !in setOf("indexed", "failed") -> "it is still being read; wait for it to finish."
    else -> null
}

/** The material of [input] that may be moved, or why it may not. */
private suspend fun McpToolKit.movable(input: MaterialMove): Result<MaterialView> {
    if (input.toWorkspaceId == input.workspaceId) return invalid("toWorkspaceId: give another workspace.")
    return materials(input.workspaceId).let { found ->
        when (found) {
            is Result.Fail -> found

            is Result.Ok -> found.data.materials.firstOrNull { it.id == input.materialId }
                ?.let { material -> unmovable(material)?.let { invalid("materialId: $it") } ?: Result.Ok(material) }
                ?: invalid("materialId: there is no material ${input.materialId} in this workspace.")
        }
    }
}

/** Why the other workspace cannot take the [source]: it is not there, or it already has that content. */
private suspend fun McpToolKit.refusedBy(files: ImportFiles, workspaceId: Int, source: ImportSource): Result.Fail? {
    val target = materials(workspaceId)
    if (target !is Result.Ok) return target as Result.Fail
    val hash = files.sha256(source.path)
    val there = (core.materials.originals(workspaceId) as? Result.Ok)?.data.orEmpty()
        .firstOrNull { files.size(it.second) == source.size && files.sha256(it.second) == hash }
        ?: return null
    val title = target.data.materials.firstOrNull { it.id == there.first }?.title
    return invalid("toWorkspaceId: it already has this content (material ${there.first}, $title).")
}

/** Checks everything a move needs, before anything is written. */
private suspend fun McpToolKit.moving(files: ImportFiles, input: MaterialMove): Result<Moving> {
    val material = when (val found = movable(input)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    val path = (core.materials.originals(input.workspaceId) as? Result.Ok)?.data
        ?.firstOrNull { it.first == material.id }?.second
    val source = path?.let { (files.file(it) as? Result.Ok)?.data }
    val refused = source?.let { refusedBy(files, input.toWorkspaceId, it) }
    return when {
        source == null -> invalid("materialId: its file is not on this computer.")

        refused != null -> refused

        else -> {
            core.openWorkspace(input.workspaceId)
            val items = (core.listItems(input.workspaceId) as? Result.Ok)?.data?.items.orEmpty()
            Result.Ok(Moving(material, source, items.count { it.materialId == material.id }))
        }
    }
}

private fun McpToolKit.movedJson(view: MaterialView, moving: Moving, dry: Boolean): JsonObject = buildJsonObject {
    if (dry) put("dryRun", true)
    put("material", json.encodeToJsonElement(MaterialView.serializer(), view))
    put("removedMaterialId", moving.material.id)
    put(
        "leftBehind",
        buildJsonObject {
            put("linkedItems", moving.linkedItems)
            put("note", "Highlights, study time, cards and links of the plan do not move with the material.")
        },
    )
}

/** Gives the copy the tags and the subject the person set on the material; answers the first failure. */
private suspend fun McpToolKit.dress(to: Int, copyId: Int, material: MaterialView): Result.Fail? {
    val tagged = material.tags.takeIf { it.isNotEmpty() }
        ?.let { core.tags.changeTags(MaterialTagsInput(to, listOf(copyId), it, emptyList())) as? Result.Fail }
    if (tagged != null || material.subject.source != SubjectSource.INFORMED) return tagged
    return core.library.setSubject(MaterialSubjectInput(to, copyId, material.subject.value)) as? Result.Fail
}

/** Adds the copy in the other workspace with the title, tags and subject of the material. */
private suspend fun McpToolKit.copy(moving: Moving, to: Int): Result<MaterialView> {
    core.openWorkspace(to)
    val material = moving.material
    val file = MaterialFile(material.filename, moving.source.bytes(), material.title)
    return when (val result = core.materials.importFiles(to, listOf(file))) {
        is Result.Fail -> result

        is Result.Ok -> result.data.materials.singleOrNull()
            ?.let { dress(to, it.id, material) ?: Result.Ok(it.copy(tags = material.tags, subject = material.subject)) }
            ?: invalid(result.data.errors.firstOrNull()?.message ?: "The copy was not made.")
    }
}

/** Copies the material to the other workspace and only then, once the copy is proven equal, removes it here. */
private suspend fun McpToolKit.move(files: ImportFiles?, input: MaterialMove, dry: Boolean): Result<JsonElement> {
    val disk = files ?: return invalid("Materials cannot be moved here.")
    val moving = when (val checked = moving(disk, input)) {
        is Result.Fail -> return checked
        is Result.Ok -> checked.data
    }
    if (dry) return Result.Ok(movedJson(moving.material, moving, true))
    val copy = when (val made = copy(moving, input.toWorkspaceId)) {
        is Result.Fail -> return made
        is Result.Ok -> made.data
    }
    val written = (core.materials.originals(input.toWorkspaceId) as? Result.Ok)?.data
        ?.firstOrNull { it.first == copy.id }?.second
    if (written == null || disk.sha256(written) != disk.sha256(moving.source.path)) {
        return invalid("The copy could not be confirmed; the material stays where it was.")
    }
    core.openWorkspace(input.workspaceId)
    return core.library.delete(MaterialIdInput(input.workspaceId, moving.material.id))
        .map { movedJson(copy, moving, false) }
}

internal fun McpToolKit.materialMoveTools(files: ImportFiles?): List<McpTool> = listOf(
    McpTool(
        "move_material",
        "Move a material to another workspace: file, title, tags and subject go; it is REMOVED from the old one and " +
            "this cannot be undone. Highlights, study time, cards and links stay behind. Try dryRun first.",
        schemaOf(
            WORKSPACE,
            Arg("materialId", INT, "The material"),
            Arg("toWorkspaceId", INT, "Where it goes"),
        ),
        writes = true,
        preview = { args -> decode<MaterialMove>(args) { move(files, it, true) } },
    ) { args -> decode<MaterialMove>(args) { move(files, it, false) } },
)
