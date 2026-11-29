/*
 * Filename: practice/QuestionViews.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.practice

import com.luk3rr.mind.core.contract.Feedback
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.QuestionOption
import com.luk3rr.mind.core.contract.QuestionView
import com.luk3rr.mind.core.store.AttemptRow
import com.luk3rr.mind.core.store.ItemDetail
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

private const val OPTION_IMAGES = "option."

/** An item of the workspace as the practice reads it from its payload (`ItemInfo` of the TypeScript review service). */
internal class QuestionInfo(
    val id: Int,
    val subtype: String,
    /** The statement of a question. */
    val front: String,
    /** The comment of a question. */
    val back: String,
    val topic: String?,
    val sourceTitle: String,
    val sourcePage: Int?,
    val quote: String,
    val pdfSource: JsonObject?,
    val options: List<FeedbackOption>,
    val answer: String?,
    val images: JsonObject,
    val isQuestion: Boolean,
)

/** Turns the stored item into the question the window sees before answering and the feedback it sees after. */
internal object QuestionViews {
    fun info(detail: ItemDetail): QuestionInfo {
        val payload = parse(detail.payloadJson)
        val question = detail.kind == "question"
        return QuestionInfo(
            id = detail.id,
            subtype = detail.subtype,
            front = text(payload, if (question) "statement" else "front"),
            back = text(payload, if (question) "explanation" else "back"),
            topic = detail.topic,
            sourceTitle = detail.sourceTitle,
            sourcePage = detail.sourcePage,
            quote = detail.quote,
            pdfSource = pdfSource(detail),
            options = if (question) options(payload) else emptyList(),
            answer = if (question) text(payload, "answer") else null,
            images = payload["images"] as? JsonObject ?: JsonObject(emptyMap()),
            isQuestion = question,
        )
    }

    /** The part of a question the window may see before it is answered: no answer key, comment or quote. */
    fun view(info: QuestionInfo): QuestionView = QuestionView(
        id = info.id,
        statement = info.front,
        subtype = info.subtype,
        topic = info.topic,
        options = info.options.map { QuestionOption(it.key, it.text) },
        images = beforeAnswer(info.images),
    )

    /** What is revealed about an answer once its feedback is released. */
    fun feedback(info: QuestionInfo, attempt: AttemptRow): Feedback = Feedback(
        attemptId = attempt.id,
        itemId = attempt.itemId,
        statement = info.front,
        correct = attempt.correct,
        answer = attempt.answer,
        correctKey = info.answer.orEmpty(),
        explanation = info.back,
        options = info.options,
        confidence = attempt.confidence,
        answeredAt = attempt.answeredAt,
        sourceTitle = info.sourceTitle,
        sourcePage = info.sourcePage,
        quote = info.quote,
        pdfSource = info.pdfSource,
        images = info.images.takeIf { it.isNotEmpty() },
    )

    /** The feedback of a pre-test answer: the same text, without the pictures (the summary leaves them out). */
    fun summaryFeedback(info: QuestionInfo, attempt: AttemptRow): Feedback = feedback(info, attempt).copy(images = null)

    private fun pdfSource(detail: ItemDetail): JsonObject? {
        val material = detail.pdfMaterialId ?: return null
        val page = detail.sourcePage ?: return null
        return JsonObject(
            mapOf(
                "materialId" to JsonPrimitive(material),
                "page" to JsonPrimitive(page),
                "quote" to JsonPrimitive(detail.quote),
            ),
        )
    }

    /** Only the pictures of the statement and of the options, without the empty fields; `null` when none is left. */
    private fun beforeAnswer(images: JsonObject): JsonObject? {
        val kept =
            images.filter { (field, refs) ->
                (field == "statement" || field.startsWith(OPTION_IMAGES)) && refs is JsonArray && refs.isNotEmpty()
            }
        return if (kept.isEmpty()) null else JsonObject(kept)
    }

    private fun options(payload: JsonObject): List<FeedbackOption> =
        (payload["options"] as? JsonArray).orEmpty().mapNotNull { entry ->
            (entry as? JsonObject)?.let { FeedbackOption(text(it, "key"), text(it, "text"), text(it, "why")) }
        }

    private fun parse(json: String): JsonObject = try {
        Json.parseToJsonElement(json).jsonObject
    } catch (@Suppress("SwallowedException") error: IllegalArgumentException) {
        JsonObject(emptyMap())
    }

    /** Like `String(payload[key] ?? "")`: text as is, other values as their JSON text. */
    private fun text(payload: JsonObject, key: String): String {
        val value: JsonElement = payload[key] ?: return ""
        return when (value) {
            JsonNull -> ""
            is JsonPrimitive -> value.contentOrNull ?: ""
            else -> value.toString()
        }
    }
}
