/*
 * Filename: assist/AssistService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.assist

import com.luk3rr.mind.core.authoring.draftProblem
import com.luk3rr.mind.core.authoring.normalizeForQuote
import com.luk3rr.mind.core.contract.AssistAction
import com.luk3rr.mind.core.contract.AssistInput
import com.luk3rr.mind.core.contract.AssistProposal
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.Message
import com.luk3rr.mind.core.llm.ModelBook
import com.luk3rr.mind.core.llm.ensureReady
import com.luk3rr.mind.core.text.trimJs
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private const val ATTEMPTS = 2

private fun stringSchema() = buildJsonObject { put("type", "string") }

private val CARD_SCHEMA = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        put("front", stringSchema())
        put("back", stringSchema())
    }
    putJsonArray("required") {
        add(JsonPrimitive("front"))
        add(JsonPrimitive("back"))
    }
}

private val QUESTION_SCHEMA = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        put("statement", stringSchema())
        putJsonObject("options") {
            put("type", "array")
            putJsonObject("items") {
                put("type", "object")
                putJsonObject("properties") {
                    put("key", stringSchema())
                    put("text", stringSchema())
                    put("why", stringSchema())
                }
                putJsonArray("required") { listOf("key", "text", "why").forEach { add(JsonPrimitive(it)) } }
            }
        }
        put("answer", stringSchema())
        put("explanation", stringSchema())
    }
    putJsonArray("required") { listOf("statement", "answer", "explanation").forEach { add(JsonPrimitive(it)) } }
}

private fun JsonElement.text(key: String): String =
    ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
        ?: throw IllegalArgumentException("$key is not a string")

/** Asks the model to improve, fix or adjust the text of one item and checks the answer; it only proposes. */
internal class AssistService(
    private val provider: LlmProvider,
    private val book: ModelBook,
    private val normalizer: TextNormalizer,
) {
    suspend fun improve(input: AssistInput): Result<AssistProposal> {
        check(input)?.let { return it }
        return try {
            book.ensureReady(provider)
            ask(input)
        } catch (failure: LlmException) {
            fail(failure.code, failure.message.orEmpty())
        }
    }

    private suspend fun ask(input: AssistInput): Result<AssistProposal> {
        val model = book.generationModel()
        val messages = buildAssistMessages(input.action, input.instruction, input.draft, input.topic, input.quote)
        var cost: Double? = null
        var problem = ""
        for (attempt in 0 until ATTEMPTS) {
            val sent = if (attempt == 0) {
                messages
            } else {
                messages + Message("user", "Your previous answer is not valid: $problem Answer again, fixing it.")
            }
            val (draft, usage) = answer(input.draft, sent, model)
            if (usage != null) cost = (cost ?: 0.0) + usage
            val found = draft?.let { draftProblem(it) { text -> normalizeForQuote(text, normalizer) } }
            if (draft != null && found == null) return Result.Ok(AssistProposal(draft, cost))
            problem = found?.message ?: "The text is too long."
        }
        return fail(
            ErrorCode.PROVIDER_ERROR,
            "O modelo devolveu uma resposta inválida. O item não foi alterado; tente de novo.",
        )
    }

    private fun check(input: AssistInput): Result.Fail? {
        val draft = input.draft
        fun refuse(field: String, message: String) =
            fail(ErrorCode.VALIDATION_ERROR, message, listOf(FieldError(field, message)))
        if (input.action == AssistAction.ADJUST && trimJs(input.instruction.orEmpty()).isEmpty()) {
            return refuse("instruction", "Descreva o ajuste que você quer.")
        }
        val text = if (draft is CardDraft) draft.front + draft.back else (draft as QuestionDraft).statement
        return if (trimJs(text).isEmpty()) {
            refuse(
                if (draft is CardDraft) "front" else "statement",
                "Escreva o texto antes de pedir ajuda ao modelo.",
            )
        } else {
            null
        }
    }

    /** The item as the model proposes it (or `null` when it cannot be built) and what the call cost. */
    private suspend fun answer(original: ItemDraft, messages: List<Message>, model: String): Pair<ItemDraft?, Double?> {
        if (original is CardDraft) {
            val options = CompleteOptions(model, purpose = "assist", schemaName = "AssistCard")
            val done = provider.complete(messages, CARD_SCHEMA, options) { it.text("front") to it.text("back") }
            val (front, back) = done.value
            return built { CardDraft(original.subtype, front, back) } to done.usage.costUsd
        }
        val question = original as QuestionDraft
        val options = CompleteOptions(model, purpose = "assist", schemaName = "AssistQuestion")
        val done = provider.complete(messages, QUESTION_SCHEMA, options) { json ->
            val listed = (json as? JsonObject)?.get("options") as? JsonArray
            listOf(json.text("statement"), json.text("answer"), json.text("explanation")) to
                listed.orEmpty().map { FeedbackOption(it.text("key"), it.text("text"), it.text("why")) }
        }
        val (texts, listed) = done.value
        return built {
            QuestionDraft(
                question.subtype,
                texts[0],
                if (question.subtype == QuestionSubtype.CERTO_ERRADO) emptyList() else listed,
                texts[1],
                texts[2],
            )
        } to done.usage.costUsd
    }

    /** The draft, or `null` when the model's text is longer than an item may be. */
    private fun built(make: () -> ItemDraft): ItemDraft? = try {
        make()
    } catch (_: IllegalArgumentException) {
        null
    }
}
