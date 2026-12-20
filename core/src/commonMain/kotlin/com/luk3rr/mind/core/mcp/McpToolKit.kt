/*
 * Filename: McpToolKit.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.serializer

internal const val MAX_ANSWER_CHARS = 60_000
internal const val MAX_REASON = 200
internal const val MAX_IMPORT_TEXT = 2_000_000
internal const val INT = "integer"
internal const val STR = "string"
internal const val OBJ = "object"
internal const val BOOL = "boolean"
internal const val ARR = "array"

/** The type and the meaning of one argument of a tool, as the client shows them to the model. */
internal class Arg(
    val name: String,
    val type: String,
    val about: String,
    val required: Boolean = true,
    /** More of the schema of the argument, such as the type of the items of a list. */
    val more: JsonObject = JsonObject(emptyMap()),
)

internal fun schemaOf(vararg args: Arg): JsonObject = buildJsonObject {
    put("type", "object")
    put(
        "properties",
        buildJsonObject {
            args.forEach { arg ->
                put(
                    arg.name,
                    JsonObject(
                        buildJsonObject {
                            put("type", arg.type)
                            put("description", arg.about)
                        } + arg.more,
                    ),
                )
            }
        },
    )
    putJsonArray("required") { args.filter { it.required }.forEach { add(JsonPrimitive(it.name)) } }
    put("additionalProperties", false)
}

internal val WORKSPACE = Arg("workspaceId", INT, "The workspace (see list_workspaces)")

/** What the tools of the MCP server share: the core they act on and the way they read arguments and write answers. */
internal class McpToolKit(val core: CoreApi) {
    val json = Json { encodeDefaults = true }

    /** Unknown keys and loose types are refused, as everywhere in the contract. */
    val strict = Json {
        ignoreUnknownKeys = false
        isLenient = false
        explicitNulls = true
    }

    /** A tool with no arguments. */
    inline fun <reified O : Any> plain(
        name: String,
        description: String,
        schema: JsonObject,
        crossinline call: suspend () -> Result<O>,
    ): McpTool = McpTool(name, description, schema, writes = false) { _ ->
        call().map { json.encodeToJsonElement(serializer<O>(), it) }
    }

    /** Builds a tool whose arguments are the [I] of the contract and whose answer is the [O] of the use case. */
    inline fun <reified I : Any, reified O : Any> tool(
        name: String,
        description: String,
        schema: JsonObject,
        writes: Boolean = false,
        crossinline call: suspend (I) -> Result<O>,
    ): McpTool = McpTool(
        name,
        description,
        schema,
        writes,
        preview = if (writes) {
            { args ->
                when (val input = decodeInput<I>(args)) {
                    is Result.Fail -> input
                    is Result.Ok -> opened(workspaceOf(args)) { Result.Ok(wouldWrite(name, args)) }
                }
            }
        } else {
            null
        },
    ) { args ->
        when (val input = decodeInput<I>(args)) {
            is Result.Fail -> input

            is Result.Ok -> opened(workspaceOf(args)) {
                call(input.data).map { json.encodeToJsonElement(serializer<O>(), it) }
            }
        }
    }

    /** What a dry run of a tool without a finer description answers: the call as it would be made. */
    fun wouldWrite(tool: String, args: JsonObject): JsonElement = buildJsonObject {
        put("dryRun", true)
        put("tool", tool)
        put("wouldApply", args)
    }

    /** The arguments of a call as the [T] of the contract, or the reason they were refused. */
    inline fun <reified T> decodeInput(args: JsonObject): Result<T> = decodeArguments(serializer<T>(), args)

    fun <T> decodeArguments(strategy: kotlinx.serialization.DeserializationStrategy<T>, args: JsonObject): Result<T> =
        try {
            Result.Ok(strict.decodeFromJsonElement(strategy, args))
        } catch (failure: IllegalArgumentException) {
            invalid("Invalid arguments: ${failure.message?.lineSequence()?.firstOrNull().orEmpty().take(MAX_REASON)}")
        }

    fun workspaceOf(args: JsonObject): Int? = (args["workspaceId"] as? JsonPrimitive)?.intOrNull

    /** Opens the workspace the call is about (it is a no-op when it is already open) and then runs the call. */
    suspend fun opened(workspaceId: Int?, block: suspend () -> Result<JsonElement>): Result<JsonElement> {
        if (workspaceId != null) {
            val session = core.openWorkspace(workspaceId)
            if (session is Result.Fail) return session
        }
        return block()
    }

    fun invalid(message: String = "Invalid arguments."): Result.Fail = fail(ErrorCode.VALIDATION_ERROR, message)

    inline fun <T, R> Result<T>.map(transform: (T) -> R): Result<R> = when (this) {
        is Result.Ok -> Result.Ok(transform(data), warnings)
        is Result.Fail -> this
    }

    /** The text the client gets for a call: the answer as JSON, cut when it would flood the model. */
    fun render(element: JsonElement): String {
        val text = json.encodeToString(JsonElement.serializer(), element)
        return if (text.length <=
            MAX_ANSWER_CHARS
        ) {
            text
        } else {
            text.take(MAX_ANSWER_CHARS) + "\n[cut: the answer is too long]"
        }
    }
}
