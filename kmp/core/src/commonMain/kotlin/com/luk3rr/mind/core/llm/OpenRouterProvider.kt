/*
 * Filename: llm/OpenRouterProvider.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.llm

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.settings.HttpFetch
import com.luk3rr.mind.core.settings.HttpReply
import com.luk3rr.mind.core.settings.KeyStore
import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

private val RETRY_STATUSES = setOf(429, 500, 502, 503, 504)
private val FENCE = Regex("^```(?:json)?\\s*([\\s\\S]*?)\\s*```$")
private const val BAD_REQUEST = 400
private const val UNAUTHORIZED = 401
private const val FORBIDDEN = 403
private const val ERROR_FROM = 400
private const val REQUEST_ATTEMPTS = 2
private const val ERROR_CHARS = 200
private const val MS_PER_SECOND = 1000
private const val DEFAULT_RETRY_DELAY_MS = 1000L
private const val DEFAULT_TIMEOUT_MS = 120_000

/** Parses a JSON answer, tolerating a markdown code fence around it. */
internal fun extractJson(text: String): JsonElement {
    val stripped = text.trim()
    return Json.parseToJsonElement(FENCE.matchEntire(stripped)?.groupValues?.get(1) ?: stripped)
}

private fun schemaInstruction(schema: JsonObject) =
    "Reply with ONLY a JSON object that validates against this JSON Schema, with no extra text:\n$schema"

/** Talks to OpenRouter: chat completions with a JSON Schema, a retry on busy answers and one on invalid ones. */
class OpenRouterProvider(
    private val keys: KeyStore,
    private val http: HttpFetch,
    private val baseUrl: String,
    private val retryDelayMs: Long = DEFAULT_RETRY_DELAY_MS,
    private val timeoutMs: Int = DEFAULT_TIMEOUT_MS,
) : LlmProvider {
    override val name = "openrouter"

    override val requiresConsent = true

    @Suppress("CyclomaticComplexMethod", "LongMethod")
    override suspend fun <T> complete(
        messages: List<Message>,
        schema: JsonObject,
        options: CompleteOptions,
        parse: (JsonElement) -> T,
    ): Completion<T> {
        val key = keys.apiKey()
            ?: throw LlmException(ErrorCode.PROVIDER_KEY_MISSING, "Configure a chave do OpenRouter em Configurações.")
        var conversation = messages
        var structured = true
        var usage = Usage()
        var lastError = "resposta vazia"
        var attempt = 0
        while (attempt <= options.maxRetries) {
            val reply = post(key, body(options, conversation, schema, structured))
            if (reply.status == BAD_REQUEST && structured && "response_format" in reply.body) {
                structured = false
                continue
            }
            val payload = payloadOf(reply)
            usage = add(usage, payload["usage"] as? JsonObject)
            val content = contentOf(payload)
            try {
                return Completion(parse(extractJson(content)), usage)
            } catch (error: SerializationException) {
                lastError = error.message.orEmpty().lines().first().take(ERROR_CHARS)
            } catch (error: IllegalArgumentException) {
                lastError = error.message.orEmpty().lines().first().take(ERROR_CHARS)
            }
            conversation = conversation + Message("assistant", content) +
                Message("user", "Your previous answer was invalid ($lastError). Reply again with ONLY valid JSON.")
            attempt += 1
        }
        throw LlmException(
            ErrorCode.PROVIDER_ERROR,
            "O modelo não devolveu uma resposta válida após ${options.maxRetries + 1} tentativas ($lastError).",
        )
    }

    private fun body(options: CompleteOptions, conversation: List<Message>, schema: JsonObject, structured: Boolean) =
        buildJsonObject {
            put("model", options.model)
            put("usage", buildJsonObject { put("include", true) })
            if (structured) {
                put("messages", messagesOf(conversation))
                put(
                    "response_format",
                    buildJsonObject {
                        put("type", "json_schema")
                        put(
                            "json_schema",
                            buildJsonObject {
                                put("name", options.schemaName)
                                put("strict", false)
                                put("schema", schema)
                            },
                        )
                    },
                )
            } else {
                put("messages", messagesOf(listOf(Message("system", schemaInstruction(schema))) + conversation))
            }
        }

    private fun messagesOf(list: List<Message>) = buildJsonArray {
        list.forEach {
            add(
                buildJsonObject {
                    put("role", it.role)
                    put("content", it.content)
                },
            )
        }
    }

    private suspend fun post(key: String, body: JsonObject): HttpReply {
        val headers = mapOf("Authorization" to "Bearer $key", "X-Title" to "MIND", "Content-Type" to "application/json")
        var problem = "falha de rede"
        for (attempt in 0 until REQUEST_ATTEMPTS) {
            try {
                val reply = http.post("$baseUrl/chat/completions", headers, body.toString(), timeoutMs)
                if (reply.status !in RETRY_STATUSES) return reply
                problem = "HTTP ${reply.status}"
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                problem = "falha de rede (${error::class.simpleName ?: "erro"})"
            }
            if (attempt == 0) delay(retryDelayMs)
        }
        throw LlmException(ErrorCode.PROVIDER_ERROR, "O provedor não respondeu: $problem.")
    }

    private fun payloadOf(reply: HttpReply): JsonObject {
        val refusal = when {
            reply.status == UNAUTHORIZED || reply.status == FORBIDDEN -> "Chave de API inválida ou sem permissão."
            reply.status >= ERROR_FROM -> "O provedor recusou a requisição (HTTP ${reply.status})."
            else -> null
        }
        val payload = if (refusal == null) {
            try {
                Json.parseToJsonElement(reply.body).jsonObject
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        } else {
            null
        }
        return payload ?: throw LlmException(
            ErrorCode.PROVIDER_ERROR,
            refusal ?: "O provedor devolveu uma resposta ilegível.",
        )
    }

    private fun contentOf(payload: JsonObject): String {
        val message = ((payload["choices"] as? JsonArray)?.firstOrNull() as? JsonObject)?.get("message") as? JsonObject
            ?: throw LlmException(ErrorCode.PROVIDER_ERROR, "O provedor devolveu uma resposta sem conteúdo.")
        return (message["content"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content.orEmpty()
    }

    private fun add(total: Usage, usage: JsonObject?): Usage {
        val cost = (usage?.get("cost") as? JsonPrimitive)?.doubleOrNull
        return Usage(
            total.promptTokens + ((usage?.get("prompt_tokens") as? JsonPrimitive)?.intOrNull ?: 0),
            total.completionTokens + ((usage?.get("completion_tokens") as? JsonPrimitive)?.intOrNull ?: 0),
            if (cost == null) total.costUsd else (total.costUsd ?: 0.0) + cost,
        )
    }
}
