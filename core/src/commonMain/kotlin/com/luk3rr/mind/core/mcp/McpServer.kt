/*
 * Filename: McpServer.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

private const val PARSE_ERROR = -32_700
private const val INVALID_REQUEST = -32_600
private const val METHOD_NOT_FOUND = -32_601
private const val INVALID_PARAMS = -32_602

/** The versions of the protocol this server speaks, the newest first. */
private val PROTOCOL_VERSIONS = listOf("2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05")

private const val INSTRUCTIONS =
    "MIND is a study app with spaced repetition over the person's own materials. Start with list_workspaces; " +
        "every other tool about a workspace takes its workspaceId. Tools never delete data."

/**
 * The MCP protocol (JSON-RPC 2.0) over the [toolbox]: `initialize`, `ping`, `tools/list` and `tools/call`. It knows
 * nothing about the network; the transport hands it one request body and sends back what it answers. [readOnly] is read
 * at each call, so the person can change the mode while a client is connected.
 */
class McpServer(
    private val toolbox: McpToolbox,
    private val appVersion: String,
    private val readOnly: () -> Boolean,
    private val audit: McpAudit = McpAudit.None,
    private val nowMs: () -> Long,
    /** Called after a tool that changes data succeeded, so the window can read its data again. */
    private val onWrite: () -> Unit = {},
) {
    private val json = Json { encodeDefaults = true }

    /** The tools the client may see now. */
    fun visibleTools(): List<McpTool> = toolbox.tools.filter { !it.writes || !readOnly() }

    /** Answers one request body; `null` when the message was a notification, which has no answer. */
    suspend fun handle(body: String): String? {
        val message = try {
            json.parseToJsonElement(body)
        } catch (@Suppress("SwallowedException") error: IllegalArgumentException) {
            return error(JsonNull, PARSE_ERROR, "Parse error")
        }
        if (message !is JsonObject) return error(JsonNull, INVALID_REQUEST, "A single request is expected")
        val id = message["id"]
        val method = (message["method"] as? JsonPrimitive)?.contentOrNull
        if (method == null) return if (id == null) null else error(id, INVALID_REQUEST, "Missing method")
        if (id == null) return null
        val params = message["params"] as? JsonObject ?: JsonObject(emptyMap())
        return when (method) {
            "initialize" -> result(id, initialize(params))
            "ping" -> result(id, JsonObject(emptyMap()))
            "tools/list" -> result(id, list())
            "tools/call" -> call(id, params)
            else -> error(id, METHOD_NOT_FOUND, "Method not found: $method")
        }
    }

    private fun initialize(params: JsonObject): JsonObject {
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

    private fun list(): JsonObject = buildJsonObject {
        put(
            "tools",
            buildJsonArray {
                visibleTools().forEach { tool ->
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

    private suspend fun call(id: JsonElement, params: JsonObject): String {
        val name = (params["name"] as? JsonPrimitive)?.contentOrNull
            ?: return error(id, INVALID_PARAMS, "Missing tool name")
        val tool = toolbox.tools.firstOrNull { it.name == name }
            ?: return error(id, INVALID_PARAMS, "Unknown tool: $name")
        val arguments = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
        val workspace = (arguments["workspaceId"] as? JsonPrimitive)?.intOrNull
        if (tool.writes && readOnly()) {
            audit.record(McpLogEntry(nowMs(), name, workspace, "refused: read-only mode"))
            return result(id, content("MIND is in read-only mode for AI clients; this tool is off.", error = true))
        }
        val answer = try {
            tool.run(arguments)
        } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
            audit.record(McpLogEntry(nowMs(), name, workspace, "error: ${failure::class.simpleName}"))
            return result(id, content("The tool failed.", error = true))
        }
        return when (answer) {
            is Result.Ok -> {
                audit.record(McpLogEntry(nowMs(), name, workspace, "ok"))
                if (tool.writes) onWrite()
                result(id, content(toolbox.render(answer.data), error = false))
            }

            is Result.Fail -> {
                audit.record(McpLogEntry(nowMs(), name, workspace, "failed: ${answer.error.code}"))
                result(id, content("${answer.error.code}: ${answer.error.message}", error = true))
            }
        }
    }

    private fun content(text: String, error: Boolean): JsonObject = buildJsonObject {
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
    }

    private fun result(id: JsonElement, payload: JsonElement): String = json.encodeToString(
        JsonObject.serializer(),
        buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("result", payload)
        },
    )

    private fun error(id: JsonElement, code: Int, message: String): String = json.encodeToString(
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
}
