/*
 * Filename: ProposedFieldsTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.assist

import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import kotlin.test.Test
import kotlin.test.assertEquals

private fun question(statement: String, vararg options: String, answer: String = "A", explanation: String = "porque") =
    QuestionDraft(
        QuestionSubtype.MULTIPLE_CHOICE,
        statement,
        options.mapIndexed { index, text -> FeedbackOption("ABCDE"[index].toString(), text, "motivo $text") },
        answer,
        explanation,
    )

class ProposedFieldsTest {
    @Test
    fun onlyTheFieldsOfACardThatDifferAreListed() {
        val now = CardDraft(CardSubtype.QA, "frente", "verso")
        val next = CardDraft(CardSubtype.QA, "frente", "verso novo")
        assertEquals(listOf(ProposedField("back", "Verso", "verso", "verso novo")), changedFields(now, next))
        assertEquals(emptyList(), changedFields(now, now))
        assertEquals(next, applyFields(now, next, setOf("back")))
        assertEquals(now, applyFields(now, next, setOf("front")))
    }

    @Test
    fun theFieldsOfAQuestionAreTakenOneByOne() {
        val now = question("enunciado", "um", "dois")
        val next = question("Enunciado.", "um", "Dois", "três", answer = "B", explanation = "Porque.")
        assertEquals(
            listOf(
                "statement",
                "option:1:text",
                "option:1:why",
                "option:2:text",
                "option:2:why",
                "answer",
                "explanation",
            ),
            changedFields(now, next).map { it.key },
        )
        val one = applyFields(now, next, setOf("option:1:text")) as QuestionDraft
        assertEquals(listOf("um", "Dois"), one.options.map { it.text })
        assertEquals("motivo dois", one.options[1].why)
        assertEquals("enunciado", one.statement)
        assertEquals(next, applyFields(now, next, changedFields(now, next).map { it.key }.toSet()))
    }

    @Test
    fun aRightOrWrongStatementGetsNoOptionsAndKindsThatDifferChangeNothing() {
        val now = QuestionDraft(QuestionSubtype.CERTO_ERRADO, "a", emptyList(), "C", "")
        val next = question("b", "um")
        val applied = applyFields(now, next, setOf("statement", "option:0:text")) as QuestionDraft
        assertEquals(emptyList(), applied.options)
        assertEquals("b", applied.statement)
        val card = CardDraft(CardSubtype.QA, "f", "v")
        assertEquals(emptyList(), changedFields(card, next))
        assertEquals(card, applyFields(card, next, setOf("front")))
    }
}
