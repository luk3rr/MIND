/*
 * Filename: ChatRows.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.File

/** The rows of the chat: its whole history. */
internal object ChatRows {
    fun read(dataDir: File, folder: String): JsonObject {
        val file = File(dataDir, "workspaces/$folder/workspace.db")
        val connection = BundledSQLiteDriver().open(file.absolutePath, 1)
        try {
            return buildJsonObject {
                put("kind", JsonPrimitive("chat"))
                put("chat", ReplayRows.query(connection, "SELECT * FROM chat_message ORDER BY id"))
            }
        } finally {
            connection.close()
        }
    }
}
