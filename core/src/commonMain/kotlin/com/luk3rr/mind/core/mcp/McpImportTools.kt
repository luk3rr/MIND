/*
 * Filename: McpImportTools.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.library.MAX_TAG
import com.luk3rr.mind.core.library.MAX_TAGS
import com.luk3rr.mind.core.library.MAX_TITLE_LENGTH
import com.luk3rr.mind.core.text.capitalTag
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
internal data class FileImport(
    val workspaceId: Int,
    val path: String,
    val title: String? = null,
    val tags: List<String> = emptyList(),
)

@Serializable
internal data class FolderImport(
    val workspaceId: Int,
    val dir: String,
    val tags: List<String> = emptyList(),
    val recursive: Boolean = false,
)

private const val NO_DISK = "Files of this computer cannot be imported here."

private fun refusedField(field: String, message: String) =
    fail(ErrorCode.VALIDATION_ERROR, "$field: $message", listOf(FieldError(field, message)))

private fun cleanTags(tags: List<String>): Result<List<String>> {
    val cleaned = tags.map(::capitalTag).filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
    return when {
        cleaned.any { it.length > MAX_TAG } -> refusedField("tags", "a tag is longer than $MAX_TAG characters.")
        cleaned.size > MAX_TAGS -> refusedField("tags", "at most $MAX_TAGS tags.")
        else -> Result.Ok(cleaned)
    }
}

/** What the person asked a file to be imported as, once it is something a material may have. */
private class Asked(val title: String?, val tags: List<String>)

private fun asked(input: FileImport): Result<Asked> {
    val title = input.title?.trim()?.takeIf { it.isNotEmpty() }
    if (title != null && title.length > MAX_TITLE_LENGTH) {
        return refusedField("title", "at most $MAX_TITLE_LENGTH characters.")
    }
    return when (val tags = cleanTags(input.tags)) {
        is Result.Fail -> tags
        is Result.Ok -> Result.Ok(Asked(title, tags.data))
    }
}

/** The answer of a single file: the material added, or the one that already has its content. */
private suspend fun McpToolKit.singleAnswer(
    workspaceId: Int,
    same: Int?,
    done: Imported,
    dry: Boolean,
): Result<JsonElement> {
    done.errors.firstOrNull()?.takeIf { done.added.isEmpty() }?.let { return refusedField("path", it.message) }
    val material = done.added.singleOrNull() ?: same?.let { materialsById(workspaceId)[it] }?.let(::viewJson)
    return Result.Ok(
        buildJsonObject {
            if (dry) put("dryRun", true)
            put("duplicate", same != null)
            put("material", material ?: JsonNull)
            if (done.errors.isNotEmpty()) put("errors", JsonArray(done.errors.map(::errorJson)))
        },
    )
}

private suspend fun McpToolKit.importFile(files: ImportFiles?, input: FileImport, dry: Boolean): Result<JsonElement> {
    val disk = files ?: return refusedField("path", NO_DISK)
    val wanted = when (val checked = asked(input)) {
        is Result.Fail -> return checked
        is Result.Ok -> checked.data
    }
    val source = when (val found = disk.file(input.path)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    val session = core.openWorkspace(input.workspaceId)
    if (session is Result.Fail) return session
    val plan = when (val checked = planned(disk, input.workspaceId, listOf(source), wanted.title)) {
        is Result.Fail -> return checked
        is Result.Ok -> checked.data
    }
    val done = importAll(input.workspaceId, plan, wanted.tags, dry)
    return singleAnswer(input.workspaceId, plan.single().same?.materialId, done, dry)
}

private suspend fun McpToolKit.importFolder(
    files: ImportFiles?,
    input: FolderImport,
    dry: Boolean,
): Result<JsonElement> {
    val disk = files ?: return refusedField("dir", NO_DISK)
    val tags = when (val checked = cleanTags(input.tags)) {
        is Result.Fail -> return checked
        is Result.Ok -> checked.data
    }
    val listing = when (val found = disk.folder(input.dir, input.recursive)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    val session = core.openWorkspace(input.workspaceId)
    if (session is Result.Fail) return session
    val plan = when (val checked = planned(disk, input.workspaceId, listing.files, null)) {
        is Result.Fail -> return checked
        is Result.Ok -> checked.data
    }
    val done = importAll(input.workspaceId, plan, tags, dry)
    return Result.Ok(
        buildJsonObject {
            if (dry) put("dryRun", true)
            put("materials", JsonArray(done.added))
            put("duplicates", JsonArray(done.duplicates))
            put("errors", JsonArray((listing.refused + done.errors).map(::errorJson)))
        },
    )
}

private inline fun <reified I : Any> McpToolKit.importTool(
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

private const val KINDS_ABOUT = "PDF, Word (.docx), Markdown or text. Import only what the person asked for."
private val TAGS_ARG = Arg(
    "tags",
    ARR,
    "Tags of the new materials",
    false,
    JsonObject(mapOf("items" to JsonObject(mapOf("type" to JsonPrimitive("string"))))),
)

internal fun McpToolKit.importTools(files: ImportFiles?): List<McpTool> = listOf(
    importTool<FileImport>(
        "import_material_file",
        "Import a file of this computer as a material; its reading goes on in the background (see the status in " +
            "list_materials). A content the workspace already has is not imported again: duplicate true. $KINDS_ABOUT",
        schemaOf(
            WORKSPACE,
            Arg("path", STR, "Absolute path of the file"),
            Arg("title", STR, "Name of the material (default: the file name)", false),
            TAGS_ARG,
        ),
    ) { input, dry -> importFile(files, input, dry) },
    importTool<FolderImport>(
        "import_materials_dir",
        "Import the files of a folder of this computer as materials, at most 100 per call. Contents the workspace " +
            "already has are listed in duplicates and refused files in errors. $KINDS_ABOUT",
        schemaOf(
            WORKSPACE,
            Arg("dir", STR, "Absolute path of the folder"),
            TAGS_ARG,
            Arg("recursive", BOOL, "Also the subfolders (default false)", false),
        ),
    ) { input, dry -> importFolder(files, input, dry) },
)
