/*
 * Filename: McpTool.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * One tool an AI client may call. [writes] marks the tools that change data: the read-only mode hides them and refuses
 * their calls. [run] gets the arguments as the client sent them.
 */
class McpTool(
    val name: String,
    val description: String,
    val schema: JsonObject,
    val writes: Boolean,
    val run: suspend (JsonObject) -> Result<JsonElement>,
)

/** One line of the record of the calls: what was called, on which workspace, and how it ended. */
data class McpLogEntry(val timeMs: Long, val tool: String, val workspaceId: Int?, val outcome: String)

/** Where the record of the calls goes. Never given the arguments or the answer of a call, only what is above. */
fun interface McpAudit {
    fun record(entry: McpLogEntry)

    companion object {
        val None = McpAudit { }
    }
}
