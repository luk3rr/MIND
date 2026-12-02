/*
 * Filename: generation/ItemRules.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.review.payloadProblem
import com.luk3rr.mind.core.text.trimJs
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.math.abs
import kotlin.math.floor

private const val LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
private val CERTO_ERRADO = listOf(OptionOut("C", "Certo", ""), OptionOut("E", "Errado", ""))
private const val EXACT_WHOLE = 1e15

/** Why a generated card is malformed for its type, or `null` when it is fine. */
internal fun cardProblem(card: CardOut, subtype: String, normalizer: TextNormalizer): String? = when {
    card.subtype != subtype -> "wrong_subtype"

    // A cloze front is a sentence of the material itself, so only the other types are checked.
    else -> payloadProblem(subtype, card.front, card.back)
        ?: "not_self_contained".takeIf { subtype != "cloze" && dependsOnSource(card.front, normalizer, letters = true) }
}

private fun statementProblem(question: QuestionOut, wanted: Profile, normalizer: TextNormalizer): String? = when {
    question.subtype != wanted.subtype -> "wrong_subtype"
    trimJs(question.statement).isEmpty() -> "empty_statement"
    dependsOnSource(question.statement, normalizer) -> "not_self_contained"
    trimJs(question.explanation).isEmpty() -> "empty_explanation"
    else -> null
}

private fun optionsProblem(question: QuestionOut, wanted: Profile, normalize: (String) -> String): String? {
    val options = question.options
    return when {
        options.size != wanted.options -> "wrong_option_count"
        options.joinToString("") { it.key } != LETTERS.take(wanted.options) -> "bad_option_keys"
        options.any { trimJs(it.text).isEmpty() || trimJs(it.why).isEmpty() } -> "empty_option"
        options.map { normalize(it.text) }.toSet().size != options.size -> "duplicate_options"
        options.none { it.key == question.answer } -> "bad_answer"
        wanted.calculation -> checkCalculation(question.calculation, options, question.answer).problem
        else -> null
    }
}

/** Why a generated question is malformed for its profile, or `null` when it is fine. */
internal fun questionProblem(
    question: QuestionOut,
    profile: String,
    normalizer: TextNormalizer,
    normalize: (String) -> String,
): String? {
    val wanted = PROFILES[profile] ?: return "unknown_profile"
    return statementProblem(question, wanted, normalizer) ?: if (wanted.subtype == "certo_errado") {
        "bad_answer".takeIf { question.answer != "C" && question.answer != "E" }
    } else {
        optionsProblem(question, wanted, normalize)
    }
}

internal fun cardPayload(card: CardOut): JsonObject = buildJsonObject {
    put("front", trimJs(card.front))
    put("back", trimJs(card.back))
}

/** A number written as JavaScript writes it: with no point when it is whole. */
private fun number(value: Double): JsonPrimitive =
    if (value == floor(value) && abs(value) < EXACT_WHOLE) JsonPrimitive(value.toLong()) else JsonPrimitive(value)

/** The payload that is stored; a calculation question keeps the expression the app confirmed. */
internal fun questionPayload(question: QuestionOut): JsonObject {
    val calculation = question.calculation
    val computed = calculation?.let { checkCalculation(it, question.options, question.answer).computed }
    val unit = calculation?.unit?.let(::trimJs)?.ifEmpty { null }
    val options = if (question.subtype == "certo_errado") {
        CERTO_ERRADO
    } else {
        question.options.map { OptionOut(it.key, trimJs(it.text), trimJs(it.why)) }
    }
    var explanation = trimJs(question.explanation)
    if (calculation != null && computed != null) {
        explanation += "\n\nConta conferida pelo app: ${trimJs(calculation.expression)} = " +
            formatNumber(computed, calculation.decimals) + unit?.let { " $it" }.orEmpty()
    }
    return buildJsonObject {
        put("statement", trimJs(question.statement))
        putJsonArray("options") {
            options.forEach {
                addJsonObject {
                    put("key", it.key)
                    put("text", it.text)
                    put("why", it.why)
                }
            }
        }
        put("answer", question.answer)
        put("explanation", explanation)
        if (calculation != null && computed != null) {
            putJsonObject("calculation") {
                put("expression", trimJs(calculation.expression))
                put("decimals", calculation.decimals)
                put("unit", unit)
                put("result", number(roundedTo(computed, calculation.decimals)))
            }
        }
    }
}
