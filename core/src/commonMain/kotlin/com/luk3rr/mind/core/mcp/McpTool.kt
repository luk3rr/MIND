/*
 * Filename: McpTool.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * One tool an AI client may call. [writes] marks the tools that change data: the read-only mode hides them and refuses
 * their calls, and they take the two controls of every write, `dryRun` and `idempotencyKey` (the server reads and
 * removes them before [run] or [preview] see the arguments). [run] gets the arguments as the client sent them;
 * [preview] checks them the same way and answers what would change, without changing anything.
 */
class McpTool(
    val name: String,
    val description: String,
    baseSchema: JsonObject,
    val writes: Boolean,
    val preview: (suspend (JsonObject) -> Result<JsonElement>)? = null,
    val run: suspend (JsonObject) -> Result<JsonElement>,
) {
    /** What the client sees: the arguments of the tool and, for a write, its two controls. */
    val schema: JsonObject = if (writes) withControls(baseSchema) else baseSchema
}

internal const val DRY_RUN = "dryRun"
internal const val IDEMPOTENCY_KEY = "idempotencyKey"

private fun withControls(base: JsonObject): JsonObject {
    val properties = base["properties"] as? JsonObject ?: JsonObject(emptyMap())
    val controls = buildJsonObject {
        put(
            DRY_RUN,
            buildJsonObject {
                put("type", "boolean")
                put(
                    "description",
                    "When true, checks the call and says what it would change, without changing anything",
                )
            },
        )
        put(
            IDEMPOTENCY_KEY,
            buildJsonObject {
                put("type", "string")
                put(
                    "description",
                    "A key you choose: repeating the same call with it within ten minutes gives the first answer " +
                        "instead of writing again",
                )
            },
        )
    }
    return JsonObject(base + ("properties" to JsonObject(properties + controls)))
}

/** One line of the record of the calls: what was called, on which workspace, and how it ended. */
data class McpLogEntry(val timeMs: Long, val tool: String, val workspaceId: Int?, val outcome: String)

/** Where the record of the calls goes. Never given the arguments or the answer of a call, only what is above. */
fun interface McpAudit {
    fun record(entry: McpLogEntry)

    companion object {
        val None = McpAudit { }
    }
}
