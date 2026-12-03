/*
 * Filename: SelectionServiceTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SelectionDiscarded
import com.luk3rr.mind.core.contract.SelectionRequest
import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.Completion
import com.luk3rr.mind.core.llm.FakeBook
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.Message
import com.luk3rr.mind.core.llm.Usage
import com.luk3rr.mind.core.store.NewDraft
import com.luk3rr.mind.core.study.MemoryWorkspace
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val PASSAGE = "A osmose é a passagem de solvente por uma membrana semipermeável."
private const val QUOTE = "passagem de solvente por uma membrana"

/** Answers with the JSON text it holds, and keeps what it was sent. */
private class Replying(var answer: String = "{}", var fails: LlmException? = null) : LlmProvider {
    override val name = "replying"
    override val requiresConsent = false
    val sent = mutableListOf<Pair<List<Message>, CompleteOptions>>()

    override suspend fun <T> complete(
        messages: List<Message>,
        schema: JsonObject,
        options: CompleteOptions,
        parse: (JsonElement) -> T,
    ): Completion<T> {
        sent += messages to options
        fails?.let { throw it }
        return Completion(parse(Json.parseToJsonElement(answer)), Usage(1, 1, 0.5))
    }
}

private fun card(front: String, quote: String = QUOTE, subtype: String = "qa") =
    """{"subtype":"$subtype","front":"$front","back":"Resposta.","quote":"$quote"}"""

private fun cards(vararg items: String) = """{"cards":[${items.joinToString(",")}]}"""

private fun request(kind: String = "card") = SelectionRequest(1, 1, 1, PASSAGE, kind)

private fun <T> Result<T>.value() = assertIs<Result.Ok<T>>(this).data

private fun Result<*>.refusal() = assertIs<Result.Fail>(this).error

class SelectionServiceTest {
    private val rows = GenerationRows().apply { materials[1] = material(1) }
    private val provider = Replying()
    private val book = FakeBook()
    private val service = SelectionService(provider, book, TextNormalizer.None)

    private suspend fun store() = GenerationFactory(Memory(MemoryWorkspace()), rows).openWorkspace("/data", "w")

    @Test
    fun onlyWhatPassesEveryCheckBecomesADraft() = runTest {
        rows.drafts += NewDraft(1, "card", "qa", """{"front":"Repetida?"}""", null, 1, "Material 1", null, QUOTE, "now")
        provider.answer = cards(
            card("O que é a osmose?"),
            card("repetida?"),
            card("Citação inventada?", "isto não está no trecho"),
            card("Segundo o texto, o que passa?"),
            card("x".repeat(6000)),
            card("O que atravessa a membrana?"),
        )
        val result = service.generate(store(), request().copy(quantity = 1, subject = "  Biologia ")).value()
        val draft = result.drafts.single()
        assertEquals("O que é a osmose?", assertIs<CardDraft>(draft.draft).front)
        assertEquals("Biologia", draft.topic)
        assertEquals(QUOTE, draft.quote)
        assertEquals(SelectionDiscarded(noSource = 1, invalid = 2, duplicate = 1), result.discarded)
        assertEquals(0.5, result.costUsd)
        assertEquals("selection", provider.sent.single().second.purpose)
    }

    @Test
    fun questionsKeepOnlyTheTypeAskedFor() = runTest {
        val option = { key: String -> """{"key":"$key","text":"T$key","why":"W$key"}""" }
        val options = listOf("A", "B", "C", "D").joinToString(",", "[", "]") { option(it) }
        provider.answer = """{"questions":[
            {"subtype":"multiple_choice","statement":"Qual passa?","options":$options,"answer":"A",
             "explanation":"Ela.","topic":"Bio","quote":"$QUOTE"},
            {"subtype":"certo_errado","statement":"O solvente passa.","answer":"C","explanation":"Passa.",
             "quote":"$QUOTE"}]}"""
        val four = service.generate(store(), request("question").copy(subtype = "multiple_choice_4")).value()
        assertEquals("Qual passa?", assertIs<QuestionDraft>(four.drafts.single().draft).statement)
        val judged = service.generate(store(), request("question").copy(subtype = "certo_errado")).value()
        assertTrue(assertIs<QuestionDraft>(judged.drafts.single().draft).options.isEmpty())
        assertEquals(2, service.generate(store(), request("question")).value().drafts.size)
    }

    @Test
    fun requestsOutsideTheLimitsNameTheFieldAndDoNotAskTheModel() = runTest {
        val bad = mapOf(
            "text" to request().copy(text = "curto"),
            "quantity" to request().copy(quantity = 21),
            "subject" to request().copy(subject = "x".repeat(201)),
            "instructions" to request().copy(instructions = "x".repeat(1001)),
            "subtype" to request().copy(subtype = "certo_errado"),
        )
        for ((field, input) in bad) {
            assertEquals(field, service.generate(store(), input).refusal().fields?.single()?.field)
        }
        val long = request().copy(text = "x".repeat(8001))
        assertEquals("text", service.estimate(store(), long).refusal().fields?.single()?.field)
        assertEquals(
            ErrorCode.MATERIAL_NOT_FOUND,
            service.estimate(store(), request().copy(materialId = 9)).refusal().code,
        )
        assertTrue(provider.sent.isEmpty())
    }

    @Test
    fun theEstimateGrowsWithThePassageAndAFailureOfTheModelIsToldAsIs() = runTest {
        val short = service.estimate(store(), request()).value()
        val longer = service.estimate(store(), request("question").copy(subject = "osmose")).value()
        assertTrue(longer.chars > short.chars)
        provider.fails = LlmException(ErrorCode.PROVIDER_ERROR, "fora do ar")
        assertEquals("fora do ar", service.generate(store(), request()).refusal().message)
        book.consent = false
        provider.fails = null
        assertEquals(1, provider.sent.size)
    }
}
