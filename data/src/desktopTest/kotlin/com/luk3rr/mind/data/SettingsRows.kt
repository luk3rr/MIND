/*
 * Filename: SettingsRows.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.File

private const val SQLITE_OPEN_READ = 1

/** The rows of `app.db` that the settings scenario records. */
internal object SettingsRows {
    fun read(dataDir: File): JsonObject {
        val connection = BundledSQLiteDriver().open(File(dataDir, "app.db").absolutePath, SQLITE_OPEN_READ)
        try {
            return buildJsonObject {
                put("kind", JsonPrimitive("settings"))
                put("setting", ReplayRows.query(connection, "SELECT key, value FROM setting ORDER BY key"))
                put(
                    "consent",
                    ReplayRows.query(connection, "SELECT provider, accepted_at AS acceptedAt FROM consent"),
                )
            }
        } finally {
            connection.close()
        }
    }
}
