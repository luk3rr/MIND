/*
 * Filename: collections/CollectionsArchiver.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.fsrs.Iso
import kotlinx.serialization.json.JsonPrimitive

internal const val COLLECTIONS_FORMAT = "mind-collections"
internal const val COLLECTIONS_FORMAT_VERSION = 1

private const val DATE_CHARS = 10
private const val SQL_SUFFIX = ".sql"

/** How the backups of the collections are described and named, and the copies the app takes on its own. */
internal class CollectionsArchiver(
    val copies: CollectionsCopies?,
    private val appVersion: String,
    private val nowMs: Clock,
) {
    private fun now() = Iso.format(nowMs())

    /** The name offered for the file of a backup, such as `mind-colecoes-2026-11-14.zip`. */
    fun fileName() = "mind-colecoes-${now().take(DATE_CHARS)}.zip"

    /** The manifest of a backup whose database has the migrations up to [revision]. */
    fun manifest(revision: String): String = listOf(
        "format" to JsonPrimitive(COLLECTIONS_FORMAT),
        "format_version" to JsonPrimitive(COLLECTIONS_FORMAT_VERSION),
        "app_version" to JsonPrimitive(appVersion),
        "schema_revision" to JsonPrimitive(revision),
        "exported_at" to JsonPrimitive(now()),
    ).joinToString(",\n", "{\n", "\n}") { (key, value) -> "  \"$key\": $value" }

    /** The name of a copy kept by the app: when it was taken and [why]; names sort by time. */
    fun copyName(why: String) = "collections-${now().replace(':', '-')}-$why"

    /** Keeps the collections as they are, with the migrations [applied], before [upcoming] changes their format. */
    suspend fun keepBeforeMigrating(applied: List<String>, upcoming: String) {
        copies?.keep(copyName("before-${upcoming.removeSuffix(SQL_SUFFIX)}"), manifest(applied.lastOrNull().orEmpty()))
    }
}
