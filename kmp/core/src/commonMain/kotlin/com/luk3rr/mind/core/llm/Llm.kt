/*
 * Filename: llm/Llm.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.llm

import com.luk3rr.mind.core.contract.ErrorCode
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** One message of a conversation with a model. */
data class Message(val role: String, val content: String)

/** Token usage of one call; [costUsd] is `null` when the provider did not report it. */
data class Usage(val promptTokens: Int = 0, val completionTokens: Int = 0, val costUsd: Double? = null)

/** What to ask of a call: the model, how many extra attempts after an invalid answer, and what the call is for. */
data class CompleteOptions(
    val model: String,
    val maxRetries: Int = DEFAULT_RETRIES,
    /** The name given to the JSON Schema sent to the model. */
    val schemaName: String = "Response",
    /** What the call is for; recorded in the cost ledger. */
    val purpose: String? = null,
) {
    companion object {
        const val DEFAULT_RETRIES = 2
    }
}

/** The answer of a call and what it used. */
data class Completion<T>(val value: T, val usage: Usage)

/** A refusal or a failure of the model layer, with the code and the message the person sees. */
class LlmException(val code: ErrorCode, message: String) : Exception(message)

/** The single door to language models: asks for a structured answer that [parse] checks. */
interface LlmProvider {
    val name: String

    val requiresConsent: Boolean

    /**
     * Sends [messages] and gives back what [parse] makes of the JSON the model answered; [schema] is the JSON Schema of
     * that answer. [parse] throws `IllegalArgumentException` for an answer that is not valid, and the model is asked
     * again up to [CompleteOptions.maxRetries] times.
     */
    suspend fun <T> complete(
        messages: List<Message>,
        schema: JsonObject,
        options: CompleteOptions,
        parse: (JsonElement) -> T,
    ): Completion<T>
}
