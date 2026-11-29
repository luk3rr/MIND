/*
 * Filename: notebook/NotebookCards.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.notebook

import com.luk3rr.mind.core.contract.FeedbackOption
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private val OPTION_FIELDS = listOf("statement", "option.A", "option.B", "option.C", "option.D", "option.E")

/** What `certo_errado` questions (true or false of the Brazilian exams) answer for "Certo". */
private const val RIGHT = "C"

/** The card subtype, front and back of the card that revisits a missed question. */
internal data class ErrorCardText(val subtype: String, val front: String, val back: String)

internal fun text(payload: JsonObject, key: String): String {
    val value: JsonElement = payload[key] ?: return ""
    return when (value) {
        is JsonPrimitive -> value.contentOrNull ?: ""
        else -> value.toString()
    }
}

private fun hasImages(images: JsonObject, field: String): Boolean = (images[field] as? JsonArray)?.isNotEmpty() == true

/** The text of the card that revisits a question answered wrongly (`errorCardText` of the TypeScript core). */
internal fun errorCardText(subtype: String, payload: JsonObject, options: List<FeedbackOption>): ErrorCardText {
    val statement = text(payload, "statement").trim()
    val explanation = text(payload, "explanation").trim()
    val answer = text(payload, "answer")
    if (subtype == "certo_errado") {
        val verdict = if (answer == RIGHT) "Verdadeiro" else "Falso"
        return ErrorCardText("true_false", statement, "$verdict. $explanation")
    }
    val images = payload["images"] as? JsonObject ?: JsonObject(emptyMap())
    val listing =
        options.joinToString("\n") { option ->
            val shown = option.text.trim().ifEmpty { if (hasImages(images, "option.${option.key}")) "(imagem)" else "" }
            "${option.key}) $shown"
        }
    val right = options.firstOrNull { it.key == answer }?.text.orEmpty()
    return ErrorCardText("qa", "$statement\n\n$listing", "Resposta: $answer) $right\n\n$explanation")
}

/**
 * The pictures of the card made from a missed question: the statement's and the options' go on the front (in that
 * order), the comment's on the back. `null` when there is none.
 */
internal fun errorCardImages(payload: JsonObject): JsonObject? {
    val images = payload["images"] as? JsonObject ?: return null
    val front = OPTION_FIELDS.flatMap { (images[it] as? JsonArray).orEmpty() }
    val back = (images["explanation"] as? JsonArray).orEmpty()
    val kept = buildMap<String, JsonElement> {
        if (front.isNotEmpty()) put("front", JsonArray(front))
        if (back.isNotEmpty()) put("back", JsonArray(back))
    }
    return if (kept.isEmpty()) null else JsonObject(kept)
}
