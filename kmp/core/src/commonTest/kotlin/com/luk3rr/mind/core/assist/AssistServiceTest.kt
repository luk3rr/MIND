/*
 * Filename: AssistServiceTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.assist

import com.luk3rr.mind.core.contract.AssistAction
import com.luk3rr.mind.core.contract.AssistInput
import com.luk3rr.mind.core.contract.AssistProposal
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.Completion
import com.luk3rr.mind.core.llm.FakeBook
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.Message
import com.luk3rr.mind.core.llm.Usage
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Answers with the JSON texts in order, and keeps the messages it was sent. */
private class Said(vararg val answers: String, val cost: Double? = null, val fails: LlmException? = null) :
    LlmProvider {
    override val name = "said"
    override val requiresConsent = false
    val sent = mutableListOf<List<Message>>()

    override suspend fun <T> complete(
        messages: List<Message>,
        schema: JsonObject,
        options: CompleteOptions,
        parse: (JsonElement) -> T,
    ): Completion<T> {
        sent += messages
        fails?.let { throw it }
        val text = answers[minOf(sent.size, answers.size) - 1]
        return Completion(parse(Json.parseToJsonElement(text)), Usage(1, 1, cost))
    }
}

private val CARD = CardDraft(CardSubtype.QA, "O que é uma célula?", "A unidade da vida.")
private val QUESTION = QuestionDraft(
    QuestionSubtype.MULTIPLE_CHOICE,
    "Qual organela produz energia?",
    listOf(FeedbackOption("A", "Mitocôndria", "Produz ATP."), FeedbackOption("B", "Ribossomo", "Faz proteínas.")),
    "A",
    "Respiração celular.",
)

class AssistServiceTest {
    private fun service(provider: LlmProvider, book: FakeBook = FakeBook()) =
        AssistService(provider, book, TextNormalizer { it })

    private fun input(
        draft: com.luk3rr.mind.core.contract.ItemDraft,
        action: AssistAction = AssistAction.IMPROVE,
        instruction: String? = null,
    ) = AssistInput(1, action, draft, instruction)

    @Test
    fun aCardIsProposedWithTheCostOfTheCall() = runTest {
        val model = Said("""{"front":"O que é uma célula?","back":"Unidade da vida."}""", cost = 0.002)
        val result = assertIs<Result.Ok<AssistProposal>>(service(model).improve(input(CARD))).data
        assertEquals(CardDraft(CardSubtype.QA, "O que é uma célula?", "Unidade da vida."), result.proposal)
        assertEquals(0.002, result.costUsd)
    }

    @Test
    fun aQuestionKeepsItsOptionsExceptInCertoErrado() = runTest {
        val answer =
            """{"statement":"Qual organela gera energia?","options":[{"key":"A","text":"Mitocôndria","why":"x"},""" +
                """{"key":"B","text":"Ribossomo","why":"z"}],""" +
                """"answer":"A","explanation":"y"}"""
        val proposal = assertIs<Result.Ok<AssistProposal>>(service(Said(answer)).improve(input(QUESTION))).data.proposal
        assertEquals(2, (proposal as QuestionDraft).options.size)
        val certo = QuestionDraft(QuestionSubtype.CERTO_ERRADO, "O núcleo respira.", emptyList(), "E", "Não.")
        val kept = assertIs<Result.Ok<AssistProposal>>(
            service(
                Said("""{"statement":"O núcleo respira?","options":[],"answer":"E","explanation":"Não."}"""),
            ).improve(input(certo)),
        ).data.proposal
        assertTrue((kept as QuestionDraft).options.isEmpty())
    }

    @Test
    fun anInvalidProposalIsRetriedOnceThenRefusedWithoutChangingTheItem() = runTest {
        val bad = """{"front":"Afirmação","back":"Talvez"}"""
        val tf = CardDraft(CardSubtype.TRUE_FALSE, "Afirmação", "Verdadeiro.")
        val model = Said(bad, cost = 0.001)
        val failure = assertIs<com.luk3rr.mind.core.contract.Result.Fail>(service(model).improve(input(tf)))
        assertEquals(ErrorCode.PROVIDER_ERROR, failure.error.code)
        assertEquals(2, model.sent.size)
        assertTrue("not valid" in model.sent[1].last().content)
        val second = Said(bad, """{"front":"Afirmação","back":"Verdadeiro. Sim."}""")
        assertIs<Result.Ok<AssistProposal>>(service(second).improve(input(tf)))
    }

    @Test
    fun aTooLongAnswerCountsAsInvalid() = runTest {
        val huge = "x".repeat(20_000)
        val failure = assertIs<Result.Fail>(
            service(Said("""{"front":"$huge","back":"b"}""")).improve(input(CARD)),
        )
        assertEquals(ErrorCode.PROVIDER_ERROR, failure.error.code)
    }

    @Test
    fun anEmptyItemOrABlankRequestNeverReachesTheModel() = runTest {
        val model = Said("{}")
        val blank = assertIs<Result.Fail>(service(model).improve(input(CardDraft(CardSubtype.QA, "", "  "))))
        assertEquals("front", blank.error.fields?.single()?.field)
        val noStatement = assertIs<Result.Fail>(
            service(model).improve(input(QuestionDraft(QuestionSubtype.CERTO_ERRADO, " ", emptyList(), "C", ""))),
        )
        assertEquals("statement", noStatement.error.fields?.single()?.field)
        val adjust = assertIs<Result.Fail>(service(model).improve(input(CARD, AssistAction.ADJUST, "   ")))
        assertEquals("instruction", adjust.error.fields?.single()?.field)
        assertTrue(model.sent.isEmpty())
    }

    @Test
    fun theGuardsOfTheBookAndTheFailuresOfTheModelBecomeRefusals() = runTest {
        val model = Said("{}")
        val noConsent = Said("{}")
        val book = FakeBook(spent = 9.0)
        val limit = assertIs<Result.Fail>(service(model, book).improve(input(CARD)))
        assertEquals(ErrorCode.MONTHLY_LIMIT_REACHED, limit.error.code)
        val down = Said(fails = LlmException(ErrorCode.PROVIDER_ERROR, "O provedor não respondeu: HTTP 503."))
        assertEquals(
            "O provedor não respondeu: HTTP 503.",
            assertIs<Result.Fail>(service(down).improve(input(CARD))).error.message,
        )
        assertTrue(noConsent.sent.isEmpty() && model.sent.isEmpty())
    }
}
