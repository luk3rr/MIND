/*
 * Filename: ReviewEdit.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions")

package com.luk3rr.mind.core.review

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewEditInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.ReviewRow
import com.luk3rr.mind.core.text.trimJs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private val CLOZE_GAP = Regex("\\{\\{c\\d+::[\\s\\S]+?\\}\\}")
private val TRUE_FALSE_BACK = Regex("^\\s*(verdadeiro|falso)\\b", RegexOption.IGNORE_CASE)
private val FRONT_PROBLEMS = setOf("empty_front", "empty_statement", "cloze_without_gap")
private val PROBLEM_MESSAGES = mapOf(
    "empty_front" to "A frente do card não pode ficar vazia.",
    "empty_back" to "O verso do card não pode ficar vazio.",
    "cloze_without_gap" to "Um card de lacuna precisa de {{c1::termo}} na frente.",
    "true_false_without_verdict" to "O verso deve começar por Verdadeiro ou Falso.",
    "empty_statement" to "O enunciado da questão não pode ficar vazio.",
    "empty_explanation" to "O comentário da questão não pode ficar vazio.",
)

internal fun invalid(field: String?, message: String) =
    fail(ErrorCode.VALIDATION_ERROR, message, field?.let { listOf(FieldError(it, message)) })

internal fun itemNotFound(id: Int) = fail(ErrorCode.ITEM_NOT_FOUND, "Não existe item com id $id.")

internal fun parse(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

internal fun JsonObject.text(key: String): String = (this[key] as? JsonPrimitive)?.content ?: ""

/** Why a card's text is malformed for its type, or `null` when it is fine. */
internal fun payloadProblem(subtype: String, front: String, back: String): String? = when {
    trimJs(front).isEmpty() -> "empty_front"
    subtype != "cloze" && trimJs(back).isEmpty() -> "empty_back"
    subtype == "cloze" && !CLOZE_GAP.containsMatchIn(front) -> "cloze_without_gap"
    subtype == "true_false" && !TRUE_FALSE_BACK.containsMatchIn(back) -> "true_false_without_verdict"
    else -> null
}

/** The field and message for a card's malformed text, or `null` when it is fine. */
internal fun cardProblemField(subtype: String, front: String, back: String): FieldError? =
    payloadProblem(subtype, front, back)?.let {
        FieldError(if (it in FRONT_PROBLEMS) "front" else "back", PROBLEM_MESSAGES[it] ?: "Texto inválido.")
    }

/** True when [field] of the item carries at least one picture. */
private fun JsonObject?.hasImages(field: String): Boolean = (this?.get(field) as? JsonArray)?.isNotEmpty() == true

/** The text a rule that asks for "something in the field" should see: the text, or a stand-in for a picture. */
private fun textOrImage(text: String, images: JsonObject?, field: String) =
    if (trimJs(text).isEmpty() && images.hasImages(field)) "[imagem]" else text

/** The problem with the edited text of an item, as a `field` and a message, or `null` when it is fine. */
private fun textProblem(row: ReviewRow, input: ReviewEditInput, images: JsonObject?): Result.Fail? {
    val question = row.kind == "question"
    val front = textOrImage(input.front, images, if (question) "statement" else "front")
    val back = textOrImage(input.back, images, if (question) "explanation" else "back")
    val problem = when {
        !question -> payloadProblem(row.subtype, front, back)
        trimJs(front).isEmpty() -> "empty_statement"
        trimJs(back).isEmpty() -> "empty_explanation"
        else -> null
    }
    return problem?.let {
        invalid(if (it in FRONT_PROBLEMS) "front" else "back", PROBLEM_MESSAGES[it] ?: "Texto inválido.")
    }
}

/**
 * The payload an item gets from an edit, in the key order the old one had so the stored text matches what the
 * TypeScript app writes; or the field that is wrong.
 */
internal fun editedPayload(row: ReviewRow, input: ReviewEditInput): Result<JsonObject> {
    val old = parse(row.payloadJson)
    val images = old["images"] as? JsonObject
    val question = row.kind == "question"
    val problem = textProblem(row, input, images) ?: if (question) choicesProblem(row, old, input, images) else null
    if (problem != null) return problem
    val next = old.toMutableMap()
    next[if (question) "statement" else "front"] = JsonPrimitive(trimJs(input.front))
    next[if (question) "explanation" else "back"] = JsonPrimitive(trimJs(input.back))
    if (question) applyChoices(row.subtype, next, input)
    return Result.Ok(JsonObject(next))
}

private fun keysOf(options: JsonArray?): List<String> = options.orEmpty().map { it.jsonObject.text("key") }

/** True/false statements always read Certo/Errado: only the verdict can change. */
private fun editsOptions(row: ReviewRow, input: ReviewEditInput) =
    row.subtype != "certo_errado" && input.options != null

private fun choicesProblem(row: ReviewRow, old: JsonObject, input: ReviewEditInput, images: JsonObject?): Result.Fail? {
    val storedKeys = keysOf(old["options"] as? JsonArray)
    val given = input.options?.takeIf { editsOptions(row, input) }
    return given?.let { optionsProblem(it, storedKeys, images) } ?: answerProblem(input, storedKeys)
}

private fun answerProblem(input: ReviewEditInput, keys: List<String>): Result.Fail? =
    if (input.answer != null && input.answer !in keys) {
        invalid("answer", "Escolha uma das alternativas como correta.")
    } else {
        null
    }

private fun applyChoices(subtype: String, next: MutableMap<String, JsonElement>, input: ReviewEditInput) {
    val given = input.options
    if (subtype != "certo_errado" && given != null) {
        next["options"] = JsonArray(
            given.map {
                JsonObject(
                    mapOf(
                        "key" to JsonPrimitive(it.key),
                        "text" to JsonPrimitive(trimJs(it.text)),
                        "why" to JsonPrimitive(trimJs(it.why)),
                    ),
                )
            },
        )
    }
    input.answer?.let { next["answer"] = JsonPrimitive(it) }
}

private fun optionsProblem(given: List<FeedbackOption>, storedKeys: List<String>, images: JsonObject?): Result.Fail? {
    if (given.joinToString("") { it.key } != storedKeys.joinToString("")) {
        return invalid("options", "As alternativas devem manter as mesmas letras.")
    }
    val seen = mutableSetOf<String>()
    return given.firstNotNullOfOrNull { option ->
        val picture = "option.${option.key}"
        val pictures = (images?.get(picture) ?: JsonArray(emptyList())).toString()
        val duplicate = "${trimJs(option.text).lowercase()}|${if (pictures == "[]") "" else pictures}"
        val message = when {
            trimJs(
                option.text,
            ).isEmpty() && !images.hasImages(picture) -> "O texto da alternativa não pode ficar vazio."

            trimJs(option.why).isEmpty() -> "A justificativa não pode ficar vazia."

            !seen.add(duplicate) -> "Duas alternativas não podem ser iguais."

            else -> null
        }
        message?.let { invalid("option:${option.key}", it) }
    }
}
