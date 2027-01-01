/*
 * Filename: McpServer.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.planning.McpSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

private const val MAX_CLIENT = 40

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
    private val idempotency = McpIdempotency(nowMs)
    private val keyed = Mutex()

    private val serverInfoTool = McpTool(
        "server_info",
        "The version of the app and of its databases, the protocol, and what this server may do now: whether the " +
            "tools that write are on (the person can turn them off) and which tools exist.",
        buildJsonObject {
            put("type", "object")
            put("properties", JsonObject(emptyMap()))
            put("additionalProperties", false)
        },
        writes = false,
    ) { _ -> Result.Ok(serverInfoJson(appVersion, toolbox.schemaVersions(), readOnly(), visibleTools())) }

    /** The tools the client may see now. */
    fun visibleTools(): List<McpTool> = (toolbox.tools + serverInfoTool).filter { !it.writes || !readOnly() }

    /**
     * Answers one request body; `null` when the message was a notification, which has no answer. [userAgent] is what
     * the request says sent it: its product name goes into the history of the cards it changes.
     */
    suspend fun handle(body: String, userAgent: String? = null): String? =
        withContext(McpSource(clientName(userAgent))) { answer(body) }

    private suspend fun answer(body: String): String? {
        val message = try {
            json.parseToJsonElement(body)
        } catch (@Suppress("SwallowedException") error: IllegalArgumentException) {
            return rpcError(JsonNull, PARSE_ERROR, "Parse error")
        }
        if (message !is JsonObject) return rpcError(JsonNull, INVALID_REQUEST, "A single request is expected")
        val id = message["id"]
        val method = (message["method"] as? JsonPrimitive)?.contentOrNull
        if (method == null) return if (id == null) null else rpcError(id, INVALID_REQUEST, "Missing method")
        if (id == null) return null
        val params = message["params"] as? JsonObject ?: JsonObject(emptyMap())
        return when (method) {
            "initialize" -> rpcResult(id, initializeJson(params, appVersion))
            "ping" -> rpcResult(id, JsonObject(emptyMap()))
            "tools/list" -> rpcResult(id, toolListJson(visibleTools()))
            "tools/call" -> call(id, params)
            else -> rpcError(id, METHOD_NOT_FOUND, "Method not found: $method")
        }
    }

    private suspend fun call(id: JsonElement, params: JsonObject): String {
        val name = (params["name"] as? JsonPrimitive)?.contentOrNull
        val tool = name?.let { wanted -> (toolbox.tools + serverInfoTool).firstOrNull { it.name == wanted } }
        val given = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
        val workspace = (given["workspaceId"] as? JsonPrimitive)?.intOrNull
        return when {
            name == null -> rpcError(id, INVALID_PARAMS, "Missing tool name")

            tool == null -> rpcError(id, INVALID_PARAMS, "Unknown tool: $name")

            !tool.writes -> finish(id, Done(tool, workspace, given), attempt(tool.run, given))

            readOnly() -> {
                audit.record(McpLogEntry(nowMs(), name, workspace, "refused: read-only mode"))
                rpcResult(id, toolContent("MIND is in read-only mode for AI clients; this tool is off.", error = true))
            }

            else -> callWrite(id, Done(tool, workspace, given))
        }
    }

    /** A write: its two controls are taken out of the arguments, then it is checked, replayed or run. */
    private suspend fun callWrite(id: JsonElement, call: Done): String {
        val controls = when (val found = WriteControls.of(call.arguments)) {
            is Result.Fail -> return finish(id, call, found)
            is Result.Ok -> found.data
        }
        val own = call.copy(arguments = controls.arguments)
        val tool = call.tool
        return when {
            controls.dryRun -> finish(id, own.copy(dry = true), attempt(tool.preview ?: noPreview(tool), own.arguments))
            controls.key == null -> finish(id, own.copy(writes = true), attempt(tool.run, own.arguments))
            else -> keyed.withLock { callKeyed(id, own.copy(writes = true, key = controls.key), controls.key) }
        }
    }

    private suspend fun callKeyed(id: JsonElement, call: Done, key: String): String =
        when (val found = idempotency.lookup(key, call.tool.name, call.arguments)) {
            is KeyLookup.Replay -> {
                audit.record(McpLogEntry(nowMs(), call.tool.name, call.workspace, "ok (replayed)"))
                rpcResult(id, toolContent(found.answer.text, error = false, replayed = true))
            }

            KeyLookup.Conflict -> finish(
                id,
                call.copy(writes = false),
                fail(ErrorCode.VALIDATION_ERROR, "idempotencyKey was already used for a different call."),
            )

            KeyLookup.Fresh -> finish(id, call, attempt(call.tool.run, call.arguments))
        }

    private fun noPreview(tool: McpTool): suspend (JsonObject) -> Result<JsonElement> =
        { _ -> fail(ErrorCode.VALIDATION_ERROR, "${tool.name} has no dryRun.") }

    /** Runs a tool; an exception becomes a failure that says what went wrong, without the data it held. */
    private suspend fun attempt(run: suspend (JsonObject) -> Result<JsonElement>, arguments: JsonObject) = try {
        run(arguments)
    } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
        val reason = failure.message?.lineSequence()?.firstOrNull().orEmpty().take(MAX_REASON)
        fail(ErrorCode.INTERNAL_ERROR, "The tool failed (${failure::class.simpleName}): $reason")
    }

    private fun finish(id: JsonElement, call: Done, answer: Result<JsonElement>): String = when (answer) {
        is Result.Ok -> {
            audit.record(McpLogEntry(nowMs(), call.tool.name, call.workspace, if (call.dry) "ok (dry run)" else "ok"))
            if (call.writes) onWrite()
            val text = toolbox.render(answer.data)
            if (call.key != null) idempotency.keep(call.key, call.tool.name, call.arguments, text)
            rpcResult(id, toolContent(text, error = false))
        }

        is Result.Fail -> {
            audit.record(McpLogEntry(nowMs(), call.tool.name, call.workspace, "failed: ${answer.error.code}"))
            val fields = answer.error.fields.orEmpty().joinToString("") { " [${it.field}: ${it.message}]" }
            rpcResult(id, toolContent("${answer.error.code}: ${answer.error.message}$fields", error = true))
        }
    }

    /** One call being served: what it asks and what the answer must do besides answering. */
    private data class Done(
        val tool: McpTool,
        val workspace: Int?,
        val arguments: JsonObject,
        val dry: Boolean = false,
        val writes: Boolean = false,
        val key: String? = null,
    )
}

/** The product of a User-Agent, such as `claude-code` of `claude-code/2.0 (cli)`. */
internal fun clientName(userAgent: String?): String? = userAgent?.trim()?.substringBefore('/')?.substringBefore(' ')
    ?.filter { it.isLetterOrDigit() || it in "-_." }?.take(MAX_CLIENT)?.ifEmpty { null }
