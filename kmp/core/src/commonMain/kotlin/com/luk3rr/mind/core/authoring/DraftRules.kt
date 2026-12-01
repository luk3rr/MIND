/*
 * Filename: authoring/DraftRules.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.authoring

import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import com.luk3rr.mind.core.images.cleanImages
import com.luk3rr.mind.core.images.textOrImage
import com.luk3rr.mind.core.review.cardProblemField
import com.luk3rr.mind.core.text.trimJs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val MIN_OPTIONS = 2
private const val MAX_OPTIONS = 5
private const val LETTERS = "ABCDE"

private val CERTO_ERRADO_OPTIONS = listOf(FeedbackOption("C", "Certo", ""), FeedbackOption("E", "Errado", ""))

private fun fail(field: String, message: String) = FieldError(field, message)

/** The first rule a draft breaks, with the field at fault, or `null` when it can be stored. */
internal fun draftProblem(draft: ItemDraft, normalize: (String) -> String): FieldError? = when (draft) {
    is CardDraft -> cardProblemField(
        draft.subtype.name.lowercase(),
        draft.front,
        draft.back,
        draft.images as? JsonObject,
    )

    is QuestionDraft -> questionProblem(draft, normalize)
}

private fun questionProblem(draft: QuestionDraft, normalize: (String) -> String): FieldError? = when {
    trimJs(textOrImage(draft.statement, draft.images as? JsonObject, "statement")).isEmpty() ->
        fail("statement", "O enunciado da questão não pode ficar vazio.")

    draft.subtype == QuestionSubtype.CERTO_ERRADO -> verdictProblem(draft)

    else -> optionsProblem(draft, normalize)
} ?: if (trimJs(textOrImage(draft.explanation, draft.images as? JsonObject, "explanation")).isEmpty()) {
    fail("explanation", "A explicação não pode ficar vazia.")
} else {
    null
}

private fun verdictProblem(draft: QuestionDraft): FieldError? = when {
    draft.options.isNotEmpty() -> fail("options", "Certo ou errado não tem alternativas.")
    draft.answer != "C" && draft.answer != "E" -> fail("answer", "Escolha Certo ou Errado.")
    else -> null
}

private fun optionsProblem(draft: QuestionDraft, normalize: (String) -> String): FieldError? {
    val options = draft.options
    if (options.size < MIN_OPTIONS || options.size > MAX_OPTIONS) {
        return fail("options", "Informe de $MIN_OPTIONS a $MAX_OPTIONS alternativas.")
    }
    if (options.joinToString("") { it.key } != LETTERS.take(options.size)) {
        return fail("options", "As alternativas devem ter as letras A, B, C... em ordem.")
    }
    val seen = mutableSetOf<String>()
    val images = draft.images as? JsonObject
    options.forEachIndexed { index, option ->
        val field = "option.${option.key}"
        val pictures = (images?.get(field) ?: JsonArray(emptyList())).toString()
        val message = when {
            trimJs(textOrImage(option.text, images, field)).isEmpty() ->
                "O texto da alternativa não pode ficar vazio." to "text"

            trimJs(option.why).isEmpty() -> "Informe o motivo desta alternativa." to "why"

            !seen.add(normalize(option.text) + "|" + if (pictures == "[]") "" else pictures) ->
                "Duas alternativas não podem ser iguais." to "text"

            else -> null
        }
        if (message != null) return fail("options.$index.${message.second}", message.first)
    }
    return if (options.none { it.key == draft.answer }) {
        fail("answer", "Escolha uma das alternativas como correta.")
    } else {
        null
    }
}

/** What is stored in `item.payload_json` for a draft that passed [draftProblem]. */
internal fun payloadOf(draft: ItemDraft): JsonObject {
    val images = cleanImages(draft.images as? JsonObject)
    val extra = if (images == null) emptyMap() else mapOf("images" to images)
    return JsonObject(textPayload(draft) + extra)
}

private fun textPayload(draft: ItemDraft): Map<String, kotlinx.serialization.json.JsonElement> = when (draft) {
    is CardDraft ->
        mapOf("front" to JsonPrimitive(trimJs(draft.front)), "back" to JsonPrimitive(trimJs(draft.back)))

    is QuestionDraft ->
        mapOf(
            "statement" to JsonPrimitive(trimJs(draft.statement)),
            "options" to JsonArray(
                (if (draft.subtype == QuestionSubtype.CERTO_ERRADO) CERTO_ERRADO_OPTIONS else draft.options).map {
                    JsonObject(
                        mapOf(
                            "key" to JsonPrimitive(it.key),
                            "text" to JsonPrimitive(trimJs(it.text)),
                            "why" to JsonPrimitive(trimJs(it.why)),
                        ),
                    )
                },
            ),
            "answer" to JsonPrimitive(draft.answer),
            "explanation" to JsonPrimitive(trimJs(draft.explanation)),
        )
}
