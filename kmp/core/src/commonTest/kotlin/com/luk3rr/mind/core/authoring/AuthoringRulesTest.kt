/*
 * Filename: AuthoringRulesTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.authoring

import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun same(text: String) = text.trim().lowercase()

private fun options(vararg texts: String) = texts.mapIndexed { index, text ->
    FeedbackOption("ABCDE"[index].toString(), text, "porque")
}

private fun question(
    options: List<FeedbackOption> = options("um", "dois"),
    answer: String = "A",
    statement: String = "Enunciado",
    explanation: String = "Explicação",
    subtype: QuestionSubtype = QuestionSubtype.MULTIPLE_CHOICE,
) = QuestionDraft(subtype, statement, options, answer, explanation)

class AuthoringRulesTest {
    private fun problem(draft: ItemDraft) = draftProblem(draft, ::same)

    @Test
    fun aCardNeedsAFrontAndABackAndAClozeNeedsAGap() {
        assertEquals("front", problem(CardDraft(CardSubtype.QA, " ", "b"))?.field)
        assertEquals("back", problem(CardDraft(CardSubtype.QA, "a", ""))?.field)
        assertEquals("front", problem(CardDraft(CardSubtype.CLOZE, "sem lacuna", ""))?.field)
        assertNull(problem(CardDraft(CardSubtype.CLOZE, "A {{c1::célula}} vive", "")))
        assertEquals("back", problem(CardDraft(CardSubtype.TRUE_FALSE, "a", "Talvez"))?.field)
        assertNull(problem(CardDraft(CardSubtype.TRUE_FALSE, "a", "Verdadeiro, porque sim")))
    }

    @Test
    fun aMultipleChoiceQuestionIsCheckedFieldByField() {
        val badLetters = listOf(FeedbackOption("A", "x", "y"), FeedbackOption("C", "z", "w"))
        val noReason = listOf(FeedbackOption("A", "x", " "), FeedbackOption("B", "y", "z"))
        assertNull(problem(question()))
        assertEquals("statement", problem(question(statement = " "))?.field)
        assertEquals("options", problem(question(options = options("um")))?.field)
        assertEquals("options", problem(question(options = badLetters))?.field)
        assertEquals("options.1.text", problem(question(options = options("igual", " IGUAL ")))?.field)
        assertEquals("options.0.text", problem(question(options = options("", "b")))?.field)
        assertEquals("options.0.why", problem(question(options = noReason))?.field)
        assertEquals("answer", problem(question(answer = "D"))?.field)
        assertEquals("explanation", problem(question(explanation = ""))?.field)
    }

    @Test
    fun certoOuErradoHasNoAlternativesAndAnswersCOrE() {
        val subtype = QuestionSubtype.CERTO_ERRADO
        assertNull(problem(question(emptyList(), "C", subtype = subtype)))
        assertEquals("options", problem(question(options("a", "b"), "C", subtype = subtype))?.field)
        assertEquals("answer", problem(question(emptyList(), "X", subtype = subtype))?.field)
    }

    @Test
    fun theStoredPayloadIsTrimmedAndCertoOuErradoGetsItsFixedOptions() {
        assertEquals(
            "{\"front\":\"a\",\"back\":\"b\"}",
            payloadOf(CardDraft(CardSubtype.QA, " a ", " b ")).toString(),
        )
        assertEquals(
            "{\"statement\":\"E\",\"options\":[{\"key\":\"C\",\"text\":\"Certo\",\"why\":\"\"}," +
                "{\"key\":\"E\",\"text\":\"Errado\",\"why\":\"\"}],\"answer\":\"C\",\"explanation\":\"x\"}",
            payloadOf(question(emptyList(), "C", "E", "x", QuestionSubtype.CERTO_ERRADO)).toString(),
        )
    }

    @Test
    fun theTextOfAQuoteIsComparedWithoutCaseSpacesQuotesOrInvisibleCharacters() {
        val normalizer = TextNormalizer { it }
        assertEquals("a \"b\" - c", normalizeForQuote("  A “b” —\n c​ ", normalizer))
        assertEquals("strasse", normalizeForQuote("Straße", normalizer))
        assertEquals("x😀y", normalizeForQuote("X😀Y", normalizer))
        assertEquals("", normalizeForQuote(" \t ", normalizer))
    }
}
