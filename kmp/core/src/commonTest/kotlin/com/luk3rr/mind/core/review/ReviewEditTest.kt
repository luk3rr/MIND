/*
 * Filename: ReviewEditTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.review

import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewEditInput
import com.luk3rr.mind.core.store.ReviewRow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private fun row(kind: String, subtype: String, payload: String) = ReviewRow(
    1, 1, kind, subtype, payload, "draft", null, null, null, "", null, "", false, "generated", "", null, null,
)

private const val QUESTION =
    "{\"statement\":\"S\",\"options\":[{\"key\":\"A\",\"text\":\"a\",\"why\":\"w\"}," +
        "{\"key\":\"B\",\"text\":\"b\",\"why\":\"w\"}],\"answer\":\"A\",\"explanation\":\"E\"}"

private fun edit(front: String, back: String, options: List<FeedbackOption>? = null, answer: String? = null) =
    ReviewEditInput(1, 1, front, back, null, options, answer)

private fun message(result: Result<*>) = assertIs<Result.Fail>(result).error.fields?.single()?.message

class ReviewEditTest {
    private val card = row("card", "qa", "{\"front\":\"f\",\"back\":\"b\"}")
    private val question = row("question", "multiple_choice", QUESTION)
    private val trueFalse = row("question", "certo_errado", QUESTION)

    @Test
    fun aCardKeepsItsKeyOrderAndTrimsTheText() {
        val result = assertIs<Result.Ok<*>>(editedPayload(card, edit(" novo ", " verso ")))
        assertEquals("{\"front\":\"novo\",\"back\":\"verso\"}", result.data.toString())
    }

    @Test
    fun aCardWithAnEmptySideIsRefusedWithTheMessageOfTheField() {
        assertEquals("A frente do card não pode ficar vazia.", message(editedPayload(card, edit(" ", "b"))))
        assertEquals("O verso do card não pode ficar vazio.", message(editedPayload(card, edit("a", ""))))
    }

    @Test
    fun aQuestionTakesNewOptionsAndAnswerAndRefusesWhatBreaksTheRules() {
        val options = listOf(FeedbackOption("A", " x ", "w"), FeedbackOption("B", "y", "z"))
        val ok = assertIs<Result.Ok<*>>(editedPayload(question, edit("S", "E", options, "B")))
        assertEquals(
            "{\"statement\":\"S\",\"options\":[{\"key\":\"A\",\"text\":\"x\",\"why\":\"w\"}," +
                "{\"key\":\"B\",\"text\":\"y\",\"why\":\"z\"}],\"answer\":\"B\",\"explanation\":\"E\"}",
            ok.data.toString(),
        )
        assertEquals("O enunciado da questão não pode ficar vazio.", message(editedPayload(question, edit("", "E"))))
        assertEquals("O comentário da questão não pode ficar vazio.", message(editedPayload(question, edit("S", ""))))
        val oneOption = listOf(FeedbackOption("A", "x", "w"))
        assertEquals(
            "As alternativas devem manter as mesmas letras.",
            message(editedPayload(question, edit("S", "E", oneOption))),
        )
        val noText = listOf(FeedbackOption("A", "", "w"), options[1])
        assertEquals(
            "O texto da alternativa não pode ficar vazio.",
            message(editedPayload(question, edit("S", "E", noText))),
        )
        val noWhy = listOf(FeedbackOption("A", "x", ""), options[1])
        assertEquals("A justificativa não pode ficar vazia.", message(editedPayload(question, edit("S", "E", noWhy))))
        val twins = listOf(FeedbackOption("A", "x", "w"), FeedbackOption("B", "X", "w"))
        assertEquals(
            "Duas alternativas não podem ser iguais.",
            message(editedPayload(question, edit("S", "E", twins))),
        )
        assertEquals(
            "Escolha uma das alternativas como correta.",
            message(editedPayload(question, edit("S", "E", answer = "D"))),
        )
    }

    @Test
    fun theOptionsOfCertoOuErradoAreNotEditableButTheVerdictIs() {
        val ignored = listOf(FeedbackOption("A", "mudou", "w"), FeedbackOption("B", "b", "w"))
        val result = assertIs<Result.Ok<*>>(editedPayload(trueFalse, edit("S", "E", ignored, "B")))
        assertEquals(
            "{\"statement\":\"S\",\"options\":[{\"key\":\"A\",\"text\":\"a\",\"why\":\"w\"}," +
                "{\"key\":\"B\",\"text\":\"b\",\"why\":\"w\"}],\"answer\":\"B\",\"explanation\":\"E\"}",
            result.data.toString(),
        )
    }
}
