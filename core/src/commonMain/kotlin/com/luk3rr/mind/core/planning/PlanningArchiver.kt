/*
 * Filename: planning/PlanningArchiver.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.fsrs.Iso
import kotlinx.serialization.json.JsonPrimitive

internal const val PLANNING_FORMAT = "mind-planning"
internal const val PLANNING_FORMAT_VERSION = 1

private const val DATE_CHARS = 10
private const val SQL_SUFFIX = ".sql"

/** How the backups of the planning are named and described, and the copies the app takes on its own. */
internal class PlanningArchiver(val copies: PlanningCopies?, private val appVersion: String, private val nowMs: Clock) {
    private fun now() = Iso.format(nowMs())

    /** The name offered for the file of a backup, such as `mind-planejamento-2026-11-14.zip`. */
    fun fileName() = "mind-planejamento-${now().take(DATE_CHARS)}.zip"

    /** The manifest of a backup whose database has the migrations up to [revision]. */
    fun manifest(revision: String): String = listOf(
        "format" to JsonPrimitive(PLANNING_FORMAT),
        "format_version" to JsonPrimitive(PLANNING_FORMAT_VERSION),
        "app_version" to JsonPrimitive(appVersion),
        "schema_revision" to JsonPrimitive(revision),
        "exported_at" to JsonPrimitive(now()),
    ).joinToString(",\n", "{\n", "\n}") { (key, value) -> "  \"$key\": $value" }

    /** The name of a copy kept by the app: when it was taken and [why]; names sort by time. */
    fun copyName(why: String) = "planning-${now().replace(':', '-')}-$why"

    /** Keeps the planning as it is, with the migrations [applied], before [upcoming] changes its format. */
    suspend fun keepBeforeMigrating(applied: List<String>, upcoming: String) {
        val name = copyName("before-${upcoming.removeSuffix(SQL_SUFFIX)}")
        copies?.keep(name, manifest(applied.lastOrNull().orEmpty()))
    }
}
