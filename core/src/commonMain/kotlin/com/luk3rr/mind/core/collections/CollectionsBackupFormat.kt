/*
 * Filename: collections/CollectionsBackupFormat.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.backup.StagedArchive
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.planning.refuse
import com.luk3rr.mind.core.store.KnownMigrations
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

internal const val COLLECTIONS_MANIFEST = "manifest.json"
internal const val COLLECTIONS_DATABASE = "collections.db"
internal const val MAX_COLLECTIONS_BYTES = 64L * 1024 * 1024
private const val MAX_MANIFEST_BYTES = 1024L * 1024
private const val WORKSPACE_FORMAT = "mind-workspace"
private const val PLANNING_FORMAT = "mind-planning"

private const val NOT_A_BACKUP = "O arquivo não é um backup das coleções do MIND."
private const val OF_A_WORKSPACE = "O arquivo é o backup de um workspace: importe-o na tela de Workspaces."
private const val OF_THE_PLANNING = "O arquivo é o backup do planejamento: importe-o na tela do Plano."
private const val NEWER = "Este backup vem de uma versão mais nova do MIND. Atualize o app para importá-lo."
private const val NO_DATABASE = "O backup não contém as coleções."
internal const val COLLECTIONS_TOO_BIG = "O backup é grande demais."
internal const val COLLECTIONS_DAMAGED = "As coleções do backup estão danificadas e não podem ser lidas."

private fun invalid(message: String): Nothing = refuse(ErrorCode.ARCHIVE_INVALID, message)

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun StagedArchive.manifest(): JsonObject? {
    val entry = members.firstOrNull { it.name == COLLECTIONS_MANIFEST }?.takeIf { it.size <= MAX_MANIFEST_BYTES }
    val bytes = entry?.let { read(it.name, MAX_MANIFEST_BYTES) }
    return bytes?.let { runCatching { Json.parseToJsonElement(it.decodeToString()) }.getOrNull() } as? JsonObject
}

/** Refuses an archive that is not a backup this app can import; answers when it was written, if it says. */
internal fun StagedArchive.requireCollectionsBackup(known: KnownMigrations): String? {
    val manifest = manifest() ?: invalid(NOT_A_BACKUP)
    when (manifest.text("format")) {
        COLLECTIONS_FORMAT -> Unit
        WORKSPACE_FORMAT -> invalid(OF_A_WORKSPACE)
        PLANNING_FORMAT -> invalid(OF_THE_PLANNING)
        else -> invalid(NOT_A_BACKUP)
    }
    val version = (manifest["format_version"] as? JsonPrimitive)?.intOrNull
    if (version == null || version > COLLECTIONS_FORMAT_VERSION ||
        manifest.text("schema_revision") !in known.collections
    ) {
        refuse(ErrorCode.ARCHIVE_INCOMPATIBLE, NEWER)
    }
    val names = members.map { it.name }
    val stranger = names.firstOrNull { it != COLLECTIONS_MANIFEST && it != COLLECTIONS_DATABASE }
    if (stranger != null) invalid("O backup contém um arquivo que não é dele: ${JsonPrimitive(stranger)}.")
    if (COLLECTIONS_DATABASE !in names) invalid(NO_DATABASE)
    if (members.sumOf { it.size } > MAX_COLLECTIONS_BYTES) invalid(COLLECTIONS_TOO_BIG)
    return manifest.text("exported_at")
}
