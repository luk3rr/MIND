/*
 * Filename: backup/BackupService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.backup

import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.text.trimJs
import com.luk3rr.mind.core.workspaces.WorkspaceRegistry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

private const val FORMAT = "mind-workspace"
private const val FORMAT_VERSION = 1
private const val MANIFEST = "manifest.json"
private const val DATABASE = "workspace.db"
private const val FILES = "files"
private const val MAX_UNPACKED_BYTES = 8L * 1024 * 1024 * 1024
private const val MAX_MEMBERS = 100_000
private const val MAX_MANIFEST_BYTES = 1024L * 1024
private const val MAX_NAME_SUFFIX = 50
private const val DEFAULT_NAME = "Workspace importado"
private const val NOT_ZIP = "O arquivo não é um .zip válido."
private const val TOO_BIG = "O backup é grande demais."
private const val BAD_MANIFEST = "O arquivo não tem um manifest.json válido."

private fun invalid(message: String) = fail(ErrorCode.ARCHIVE_INVALID, message)

private fun incompatible(message: String) = fail(ErrorCode.ARCHIVE_INCOMPATIBLE, message)

/** A safe file name such as `mind-biologia-2026-11-14.zip`. */
internal fun downloadName(name: String, nowMs: Long): String {
    val slug = name.lowercase().map { if (it.isLetterOrDigit()) it else '-' }.joinToString("").trim('-')
    return "mind-${slug.ifEmpty { "workspace" }}-${Iso.format(nowMs).take(DATE_CHARS)}.zip"
}

private const val DATE_CHARS = 10

/** The manifest the way `JSON.stringify(manifest, null, 2)` writes it. */
internal fun manifestText(appVersion: String, revision: String, name: String, exportedAt: String): String {
    fun field(key: String, value: String) = "  \"$key\": ${JsonPrimitive(value)}"
    return listOf(
        "  \"format\": ${JsonPrimitive(FORMAT)}",
        "  \"format_version\": $FORMAT_VERSION",
        field("app_version", appVersion),
        field("schema_revision", revision),
        field("workspace_name", name),
        field("exported_at", exportedAt),
    ).joinToString(",\n", "{\n", "\n}")
}

/** The names of the members that may be in a backup: the manifest, the database and what is under `files/`. */
private fun allowed(name: String): Boolean = name == MANIFEST || name == DATABASE || name.split('/').first() == FILES

/** A path that climbs out of the archive, is absolute or names a drive: the zip reader refuses them all. */
private fun unsafe(name: String) = name.startsWith("/") || name.contains('\\') || name.split('/').contains("..") ||
    Regex("^[A-Za-z]:").containsMatchIn(name)

/** Writes the backup of a workspace and makes a workspace of one. */
internal class BackupService(
    private val registry: WorkspaceRegistry,
    private val archives: WorkspaceArchives?,
    private val known: KnownMigrations,
    private val appVersion: String,
    private val nowMs: () -> Long,
    /** Runs on the workspace an import made, so it does not share its sync identity with the original here. */
    private val renewIdentity: suspend (workspaceId: Int) -> Unit = {},
) {
    suspend fun fileName(workspaceId: Int): Result<String> {
        val row =
            registry.find(workspaceId)
                ?: return fail(ErrorCode.WORKSPACE_NOT_FOUND, "Não existe workspace com id $workspaceId.")
        return Result.Ok(downloadName(row.name, nowMs()))
    }

    suspend fun export(workspaceId: Int, sink: ByteSink): Result<EmptyOutput> {
        val row =
            registry.find(workspaceId)
                ?: return fail(ErrorCode.WORKSPACE_NOT_FOUND, "Não existe workspace com id $workspaceId.")
        val files = archives ?: return fail(ErrorCode.OPEN_FAILED, "Este aparelho não grava backups.")
        val manifest = manifestText(appVersion, known.workspace.lastOrNull().orEmpty(), row.name, Iso.format(nowMs()))
        files.write(row.folder, manifest, sink)
        return Result.Ok(EmptyOutput())
    }

    /**
     * Keeps the backup of a workspace about to be deleted in `deleted-workspaces/` of the data folder and answers
     * where it is; it can be imported like any other backup. Throws when it cannot be kept.
     */
    suspend fun keep(workspaceId: Int): String {
        val row = checkNotNull(registry.find(workspaceId)) { "there is no workspace $workspaceId" }
        val files = checkNotNull(archives) { "this device does not write backups" }
        val manifest = manifestText(appVersion, known.workspace.lastOrNull().orEmpty(), row.name, Iso.format(nowMs()))
        return files.keep(row.folder, manifest, downloadName(row.name, nowMs()))
    }

    suspend fun import(source: ByteSource): Result<WorkspaceInfo> {
        val files = archives ?: return fail(ErrorCode.OPEN_FAILED, "Este aparelho não lê backups.")
        val staged = files.stage(source) ?: return invalid(NOT_ZIP)
        staged.use {
            val problem = check(it)
            if (problem != null) return problem
            val manifest = checkNotNull(manifestOf(it))
            val base = trimJs(
                manifest["workspace_name"]?.let { name ->
                    (name as? JsonPrimitive)?.contentOrNull
                }.orEmpty(),
            )
                .ifEmpty { DEFAULT_NAME }
            val made = named(base, it)
            if (made is Result.Ok) renewIdentity(made.data.id)
            return made
        }
    }

    /** The first refusal of the archive, or `null` when it can be imported. */
    private fun check(staged: StagedArchive): Result.Fail? {
        val members = staged.members
        if (members.size > MAX_MEMBERS) return invalid(TOO_BIG)
        if (members.any { unsafe(it.name) }) return invalid(NOT_ZIP)
        return manifestProblem(staged) ?: memberProblem(members.map { it.name }, members.sumOf { it.size })
    }

    private fun manifestOf(staged: StagedArchive): JsonObject? {
        val entry = staged.members.firstOrNull { it.name == MANIFEST }
        val bytes = if (entry == null ||
            entry.size > MAX_MANIFEST_BYTES
        ) {
            null
        } else {
            staged.read(MANIFEST, MAX_MANIFEST_BYTES)
        }
        return bytes?.let { runCatching { Json.parseToJsonElement(it.decodeToString()) }.getOrNull() } as? JsonObject
    }

    private fun manifestProblem(staged: StagedArchive): Result.Fail? {
        val entry = staged.members.firstOrNull { it.name == MANIFEST }
        val bytes = if (entry == null ||
            entry.size > MAX_MANIFEST_BYTES
        ) {
            null
        } else {
            staged.read(MANIFEST, MAX_MANIFEST_BYTES)
        }
        val parsed = bytes?.let { runCatching { Json.parseToJsonElement(it.decodeToString()) }.getOrNull() }
        if (parsed == null) return invalid(BAD_MANIFEST)
        val manifest = parsed as? JsonObject ?: return invalid("O arquivo não é um backup de workspace do MIND.")
        val version = (manifest["format_version"] as? JsonPrimitive)?.intOrNull
        return when {
            (manifest["format"] as? JsonPrimitive)?.contentOrNull != FORMAT ->
                invalid("O arquivo não é um backup de workspace do MIND.")

            version == null || version > FORMAT_VERSION ->
                incompatible("Este backup vem de uma versão mais nova do MIND. Atualize o app para importá-lo.")

            (manifest["schema_revision"] as? JsonPrimitive)?.contentOrNull !in known.workspace ->
                incompatible("O banco do backup tem uma versão desconhecida; atualize o MIND e tente de novo.")

            else -> null
        }
    }

    private fun memberProblem(names: List<String>, total: Long): Result.Fail? = when {
        total > MAX_UNPACKED_BYTES -> invalid(TOO_BIG)

        DATABASE !in names -> invalid("O backup não contém o banco de dados.")

        else -> names.firstOrNull { !allowed(it) }?.let {
            invalid("O backup contém um caminho não permitido: ${JsonPrimitive(it)}.")
        }
    }

    /** Makes the workspace, with a suffix on the name while it is taken. */
    private suspend fun named(base: String, staged: StagedArchive): Result<WorkspaceInfo> {
        var suffix = 0
        while (true) {
            val name = when (suffix) {
                0 -> base
                1 -> "$base (importado)"
                else -> "$base (importado $suffix)"
            }
            val result = registry.createFrom(name) { root ->
                if (!staged.extract(root, MAX_UNPACKED_BYTES)) throw IllegalStateException(TOO_BIG)
            }
            val taken = result is Result.Fail && result.error.fields?.any { it.field == "name" } == true
            if (!taken || suffix >= MAX_NAME_SUFFIX) return result
            suffix += 1
        }
    }
}
