/*
 * Filename: McpImportRun.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.MaterialFileError
import com.luk3rr.mind.core.contract.MaterialTagsInput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.ingestion.MaterialFile
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A material that already has the content of a file, or the earlier file of the same call that does. */
internal class Same(val materialId: Int?, val path: String)

/** One file of a call: what it is, the title it takes and what already has its content. */
internal class Planned(val source: ImportSource, val title: String?, val same: Same?)

/** Tells which of the [sources] the workspace already has, comparing sizes first and only then the contents. */
internal suspend fun McpToolKit.planned(
    disk: ImportFiles,
    workspaceId: Int,
    sources: List<ImportSource>,
    title: String?,
): Result<List<Planned>> {
    val originals = when (val listed = core.materials.originals(workspaceId)) {
        is Result.Fail -> return listed
        is Result.Ok -> listed.data
    }
    val sizes = originals.map { (id, path) -> Triple(id, path, disk.size(path)) }.groupBy { it.third }
    val seen = mutableMapOf<String, String>()
    return Result.Ok(
        sources.map { source ->
            val hash = disk.sha256(source.path)
            val existing = sizes[source.size].orEmpty().firstOrNull { disk.sha256(it.second) == hash }
            val earlier = hash?.let(seen::get)
            if (hash != null) seen.getOrPut(hash) { source.path }
            val same = existing?.let { Same(it.first, it.second) } ?: earlier?.let { Same(null, it) }
            Planned(source, title, same)
        },
    )
}

internal suspend fun McpToolKit.materialsById(workspaceId: Int): Map<Int, MaterialView> =
    (core.library.list(WorkspaceOnlyInput(workspaceId)) as? Result.Ok)?.data?.materials.orEmpty().associateBy { it.id }

internal fun McpToolKit.viewJson(view: MaterialView): JsonElement =
    json.encodeToJsonElement(MaterialView.serializer(), view)

internal fun errorJson(error: MaterialFileError): JsonObject = buildJsonObject {
    put("file", error.file)
    put("reason", error.message)
}

/** What became (or, on a dry run, would become) of the files of a call. */
internal class Imported {
    val added = mutableListOf<JsonElement>()
    val duplicates = mutableListOf<JsonObject>()
    val errors = mutableListOf<MaterialFileError>()
}

private fun duplicateJson(source: ImportSource, materialId: Int?, sameAs: String?): JsonObject = buildJsonObject {
    put("file", source.path)
    put("materialId", materialId?.let(::JsonPrimitive) ?: JsonNull)
    if (sameAs != null) put("sameContentAs", sameAs)
}

private fun wouldAdd(planned: Planned, tags: List<String>): JsonObject = buildJsonObject {
    put("file", planned.source.path)
    put("title", planned.title ?: planned.source.name.substringBeforeLast('.'))
    put("bytes", planned.source.size)
    put("tags", JsonArray(tags.map(::JsonPrimitive)))
}

private suspend fun McpToolKit.add(workspaceId: Int, planned: Planned, tags: List<String>, into: Imported): Int? {
    val file = MaterialFile(planned.source.name, planned.source.bytes(), planned.title)
    return when (val result = core.materials.importFiles(workspaceId, listOf(file))) {
        is Result.Fail -> {
            into.errors += MaterialFileError(planned.source.path, result.error.message)
            null
        }

        is Result.Ok -> {
            result.data.errors.forEach { into.errors += MaterialFileError(planned.source.path, it.message) }
            val view = result.data.materials.singleOrNull()
            if (view != null && tags.isNotEmpty()) {
                val tagged = core.tags.changeTags(MaterialTagsInput(workspaceId, listOf(view.id), tags, emptyList()))
                if (tagged is Result.Fail) {
                    into.errors += MaterialFileError(planned.source.path, tagged.error.message)
                }
            }
            view?.id
        }
    }
}

/** Imports the files that are new; with [dry] only says what would happen. */
internal suspend fun McpToolKit.importAll(
    workspaceId: Int,
    plan: List<Planned>,
    tags: List<String>,
    dry: Boolean,
): Imported {
    val into = Imported()
    val ids = mutableMapOf<String, Int>()
    val added = mutableListOf<Int>()
    plan.forEach { planned ->
        val same = planned.same
        when {
            same != null -> into.duplicates += duplicateJson(
                planned.source,
                same.materialId ?: ids[same.path],
                same.path.takeIf { same.materialId == null },
            )

            dry -> into.added += wouldAdd(planned, tags)

            else -> add(workspaceId, planned, tags, into)?.let {
                ids[planned.source.path] = it
                added += it
            }
        }
    }
    if (added.isNotEmpty()) {
        val views = materialsById(workspaceId)
        added.forEach { id -> views[id]?.let { into.added += viewJson(it) } }
    }
    return into
}
