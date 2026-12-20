/*
 * Filename: McpWire.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Contract
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

internal const val PARSE_ERROR = -32_700
internal const val INVALID_REQUEST = -32_600
internal const val METHOD_NOT_FOUND = -32_601
internal const val INVALID_PARAMS = -32_602

/** The versions of the protocol this server speaks, the newest first. */
internal val PROTOCOL_VERSIONS = listOf("2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05")

private const val INSTRUCTIONS =
    "MIND is a study app with spaced repetition over the person's own materials. Start with list_workspaces; " +
        "every other tool about a workspace takes its workspaceId. The study plan has no workspace: see " +
        "list_plan_subjects and list_plan_tasks. Tools never delete data. Every tool that writes accepts dryRun " +
        "(checks and says what would change) and idempotencyKey (repeating the call within ten minutes answers the " +
        "first answer). server_info says what this server may do now."

private val wire = Json { encodeDefaults = true }

internal fun rpcResult(id: JsonElement, payload: JsonElement): String = wire.encodeToString(
    JsonObject.serializer(),
    buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put("result", payload)
    },
)

internal fun rpcError(id: JsonElement, code: Int, message: String): String = wire.encodeToString(
    JsonObject.serializer(),
    buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put(
            "error",
            buildJsonObject {
                put("code", code)
                put("message", message)
            },
        )
    },
)

/** What a tool call answers: one text, and whether it is an error. */
internal fun toolContent(text: String, error: Boolean, replayed: Boolean = false): JsonObject = buildJsonObject {
    put(
        "content",
        buildJsonArray {
            add(
                buildJsonObject {
                    put("type", "text")
                    put("text", text)
                },
            )
        },
    )
    put("isError", error)
    if (replayed) {
        put("_meta", buildJsonObject { put("replayed", true) })
    }
}

internal fun initializeJson(params: JsonObject, appVersion: String): JsonObject {
    val asked = (params["protocolVersion"] as? JsonPrimitive)?.contentOrNull
    return buildJsonObject {
        put("protocolVersion", if (asked in PROTOCOL_VERSIONS) asked else PROTOCOL_VERSIONS.first())
        put("capabilities", buildJsonObject { put("tools", buildJsonObject { put("listChanged", false) }) })
        put(
            "serverInfo",
            buildJsonObject {
                put("name", "mind")
                put("version", appVersion)
            },
        )
        put("instructions", INSTRUCTIONS)
    }
}

internal fun toolListJson(tools: List<McpTool>): JsonObject = buildJsonObject {
    put(
        "tools",
        buildJsonArray {
            tools.forEach { tool ->
                add(
                    buildJsonObject {
                        put("name", tool.name)
                        put("description", tool.description)
                        put("inputSchema", tool.schema)
                        put(
                            "annotations",
                            buildJsonObject {
                                put("readOnlyHint", !tool.writes)
                                put("destructiveHint", false)
                            },
                        )
                    },
                )
            }
        },
    )
}

/** The answer of `server_info`. */
internal fun serverInfoJson(
    appVersion: String,
    schemas: Map<String, String>,
    readOnly: Boolean,
    visible: List<McpTool>,
): JsonObject = buildJsonObject {
    put("app", "mind")
    put("appVersion", appVersion)
    put("contractVersion", Contract.VERSION)
    put("protocolVersion", PROTOCOL_VERSIONS.first())
    put("schemas", JsonObject(schemas.mapValues { JsonPrimitive(it.value) }))
    put("readOnly", readOnly)
    put("writeToolsEnabled", !readOnly)
    put("tools", buildJsonArray { visible.forEach { add(JsonPrimitive(it.name)) } })
    put("writeTools", buildJsonArray { visible.filter { it.writes }.forEach { add(JsonPrimitive(it.name)) } })
}
