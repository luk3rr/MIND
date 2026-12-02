/*
 * Filename: OpenRouterProviderTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.llm

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.KeySource
import com.luk3rr.mind.core.settings.HttpFetch
import com.luk3rr.mind.core.settings.HttpReply
import com.luk3rr.mind.core.settings.KeyStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class Key(val value: String?) : KeyStore {
    override fun apiKey() = value

    override fun source() = if (value == null) null else KeySource.STORED

    override fun save(key: String) = Unit

    override fun clear() = Unit
}

/** Answers the requests in order; an `Exception` in the list is thrown instead of answered. */
private class Replies(vararg val script: Any) : HttpFetch {
    val sent = mutableListOf<Triple<String, Map<String, String>, String>>()

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Int) = error("not used")

    override suspend fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int): HttpReply {
        sent += Triple(url, headers, body)
        val next = script[minOf(sent.size, script.size) - 1]
        if (next is Exception) throw next
        return next as HttpReply
    }
}

private fun ok(content: String, usage: String = """"usage":{"prompt_tokens":10,"completion_tokens":5,"cost":0.001}""") =
    HttpReply(200, """{"choices":[{"message":{"content":${JsonPrimitive(content)}}}],$usage}""")

private val SCHEMA = JsonObject(mapOf("type" to JsonPrimitive("object")))

private fun valid(json: JsonElement): String =
    json.jsonObject["text"]?.jsonPrimitive?.content ?: throw IllegalArgumentException("text is missing")

class OpenRouterProviderTest {
    private val ask = listOf(Message("user", "oi"))
    private val options = CompleteOptions("m/x", schemaName = "Thing")

    private fun provider(http: HttpFetch, key: String? = "sk-or-1") =
        OpenRouterProvider(Key(key), http, "https://example.test", retryDelayMs = 0)

    @Test
    fun withoutAKeyNothingIsSent() = runTest {
        val http = Replies(ok("{}"))
        val failure = assertFailsWith<LlmException> { provider(http, null).complete(ask, SCHEMA, options, ::valid) }
        assertEquals(ErrorCode.PROVIDER_KEY_MISSING, failure.code)
        assertTrue(http.sent.isEmpty())
    }

    @Test
    fun anAnswerInAFenceIsReadAndTheUsageAndTheRequestAreWhatTheyShouldBe() = runTest {
        val http = Replies(ok("```json\n{\"text\":\"feito\"}\n```"))
        val done = provider(http).complete(ask, SCHEMA, options, ::valid)
        assertEquals("feito", done.value)
        assertEquals(Usage(10, 5, 0.001), done.usage)
        val (url, headers, body) = http.sent.single()
        assertEquals("https://example.test/chat/completions", url)
        assertEquals("Bearer sk-or-1", headers["Authorization"])
        val sent = kotlinx.serialization.json.Json.parseToJsonElement(body).jsonObject
        assertEquals("m/x", sent["model"]?.jsonPrimitive?.content)
        assertEquals(
            "Thing",
            sent["response_format"]?.jsonObject?.get("json_schema")?.jsonObject?.get("name")?.jsonPrimitive?.content,
        )
    }

    @Test
    fun aUsageWithoutCostStaysWithoutCost() = runTest {
        val done = provider(Replies(ok("{\"text\":\"a\"}", "\"x\":1"))).complete(ask, SCHEMA, options, ::valid)
        assertEquals(Usage(0, 0, null), done.usage)
    }

    @Test
    fun aModelThatRefusesTheSchemaIsAskedAgainWithTheSchemaInThePrompt() = runTest {
        val http = Replies(HttpReply(400, "bad response_format"), ok("{\"text\":\"a\"}"))
        assertEquals("a", provider(http).complete(ask, SCHEMA, options, ::valid).value)
        assertEquals(2, http.sent.size)
        assertTrue("response_format" !in http.sent[1].third)
        assertTrue("JSON Schema" in http.sent[1].third)
    }

    @Test
    fun aBusyAnswerOrAFailedConnectionIsTriedOnceMore() = runTest {
        assertEquals(
            "a",
            provider(Replies(HttpReply(503, ""), ok("{\"text\":\"a\"}"))).complete(ask, SCHEMA, options, ::valid).value,
        )
        val net = Replies(java.io.IOException("down"), ok("{\"text\":\"b\"}"))
        assertEquals("b", provider(net).complete(ask, SCHEMA, options, ::valid).value)
        val twice = assertFailsWith<LlmException> {
            provider(Replies(HttpReply(429, ""))).complete(ask, SCHEMA, options, ::valid)
        }
        assertEquals("O provedor não respondeu: HTTP 429.", twice.message)
        val down = assertFailsWith<LlmException> {
            provider(Replies(java.io.IOException("down"))).complete(ask, SCHEMA, options, ::valid)
        }
        assertTrue("falha de rede" in down.message.orEmpty())
    }

    @Test
    fun theProviderRefusalsHaveTheirOwnMessages() = runTest {
        suspend fun failure(reply: HttpReply) = assertFailsWith<LlmException> {
            provider(Replies(reply)).complete(ask, SCHEMA, options, ::valid)
        }.message
        assertEquals("Chave de API inválida ou sem permissão.", failure(HttpReply(401, "")))
        assertEquals("Chave de API inválida ou sem permissão.", failure(HttpReply(403, "")))
        assertEquals("O provedor recusou a requisição (HTTP 422).", failure(HttpReply(422, "")))
        assertEquals("O provedor devolveu uma resposta ilegível.", failure(HttpReply(200, "<html>")))
        assertEquals("O provedor devolveu uma resposta sem conteúdo.", failure(HttpReply(200, "{\"choices\":[]}")))
    }

    @Test
    fun anInvalidAnswerIsCorrectedByTheModelAndGivesUpAfterTheRetries() = runTest {
        val fixed = Replies(ok("{}"), ok("não é json"), ok("{\"text\":\"ok\"}"))
        val done = provider(fixed).complete(ask, SCHEMA, options, ::valid)
        assertEquals("ok", done.value)
        assertEquals(Usage(30, 15, 0.003).promptTokens, done.usage.promptTokens)
        assertTrue("Your previous answer was invalid" in fixed.sent[1].third)
        val never = Replies(ok("{}"))
        val failure = assertFailsWith<LlmException> { provider(never).complete(ask, SCHEMA, options, ::valid) }
        assertEquals(ErrorCode.PROVIDER_ERROR, failure.code)
        assertTrue("3 tentativas" in failure.message.orEmpty())
        assertEquals(3, never.sent.size)
    }

    @Test
    fun aNullContentIsAnInvalidAnswer() = runTest {
        val empty = HttpReply(200, """{"choices":[{"message":{"content":null}}]}""")
        val failure = assertFailsWith<LlmException> {
            provider(Replies(empty)).complete(ask, SCHEMA, CompleteOptions("m", maxRetries = 0), ::valid)
        }
        assertTrue("1 tentativas" in failure.message.orEmpty())
        assertNull(extractJson("null").let { (it as? JsonPrimitive)?.takeIf { p -> p.isString } })
    }
}
