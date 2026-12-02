/*
 * Filename: generation/Answers.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal val CARD_SUBTYPES = listOf("qa", "cloze", "compare", "true_false")
private val QUESTION_SHAPES = listOf("certo_errado", "multiple_choice")
private const val MAX_DECIMALS = 6

/** The excerpt and the passage a generated item says it comes from. */
internal class SourceOut(val chunkId: Int, val quote: String)

internal class CardOut(
    val subtype: String,
    val front: String,
    val back: String,
    val topic: String?,
    val source: SourceOut,
)

internal class OptionOut(val key: String, val text: String, val why: String, val value: Double? = null)

internal class CalculationOut(val expression: String, val decimals: Int, val unit: String?)

internal class QuestionOut(
    val subtype: String,
    val statement: String,
    val options: List<OptionOut>,
    val answer: String,
    val explanation: String,
    val topic: String?,
    val calculation: CalculationOut?,
    val source: SourceOut,
)

/** One verdict of a reviewer on the item at [index]. */
internal class VerdictOut(val index: Int, val passed: Boolean, val reason: String)

private fun sourceOf(json: JsonElement?): SourceOut {
    val fields = json.asObject()
    return SourceOut(fields["chunk_id"].asInt(), fields["quote"].asText())
}

private fun cardOf(json: JsonElement): CardOut {
    val fields = json.asObject()
    return CardOut(
        fields.choice("subtype", CARD_SUBTYPES),
        fields["front"].asText(),
        fields["back"].asText(),
        fields["topic"].optional { it.asText() },
        sourceOf(fields["source"]),
    )
}

private fun optionOf(json: JsonElement): OptionOut {
    val fields = json.asObject()
    return OptionOut(
        fields["key"].asText(),
        fields["text"].asText(),
        fields["why"].asText(),
        fields["value"].optional { it.asNumber() },
    )
}

private fun calculationOf(json: JsonElement): CalculationOut {
    val fields = json.asObject()
    val decimals = fields["decimals"].asInt().takeIf { it in 0..MAX_DECIMALS } ?: invalid()
    return CalculationOut(fields["expression"].asText(), decimals, fields["unit"].optional { it.asText() })
}

private fun questionOf(json: JsonElement): QuestionOut {
    val fields = json.asObject()
    return QuestionOut(
        subtype = fields.choice("subtype", QUESTION_SHAPES),
        statement = fields["statement"].asText(),
        options = if ("options" in fields) fields["options"].asList().map(::optionOf) else emptyList(),
        answer = fields["answer"].asText(),
        explanation = fields["explanation"].asText(),
        topic = fields["topic"].optional { it.asText() },
        calculation = fields["calculation"].optional(::calculationOf),
        source = sourceOf(fields["source"]),
    )
}

internal fun parseCardBatch(json: JsonElement): List<CardOut> = json.asObject()["cards"].asList().map(::cardOf)

internal fun parseQuestionBatch(json: JsonElement): List<QuestionOut> =
    json.asObject()["questions"].asList().map(::questionOf)

private fun verdicts(json: JsonElement, flag: String): List<VerdictOut> = json.asObject()["verdicts"].asList().map {
    val fields = it.asObject()
    val reason = if ("reason" in fields) fields["reason"].asText() else ""
    VerdictOut(fields["index"].asInt(), fields[flag].asFlag(), reason)
}

internal fun parseJudgeBatch(json: JsonElement) = verdicts(json, "supported")

internal fun parseRelevanceBatch(json: JsonElement) = verdicts(json, "in_scope")
