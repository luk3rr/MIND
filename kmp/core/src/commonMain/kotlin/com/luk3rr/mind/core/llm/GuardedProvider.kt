/*
 * Filename: llm/GuardedProvider.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.llm

import com.luk3rr.mind.core.contract.ErrorCode
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** What the guard needs to know and write: the consent, the limit, what was spent and the ledger of costs. */
interface ModelBook {
    suspend fun keyConfigured(): Boolean

    suspend fun consentGiven(provider: String): Boolean

    suspend fun monthlyLimit(): Double

    suspend fun spentThisMonth(): Double

    /** The month "YYYY-MM" the costs are counted in. */
    fun month(): String

    suspend fun generationModel(): String

    /** The model that analyzes materials. */
    suspend fun analysisModel(): String = generationModel()

    /** The model that reviews what was generated. */
    suspend fun judgeModel(): String = generationModel()

    /** The estimated cost of a call, or `null` when the price of the model is not known. */
    suspend fun estimate(model: String, promptChars: Int, maxCompletionTokens: Int): Double? = null

    /** Stores one call and gives its cost: the one the provider reported, else tokens times the price. */
    suspend fun record(provider: String, model: String, purpose: String, usage: Usage): Double
}

private const val CENTS = 100

private fun twoDecimals(value: Double): String {
    val cents = Math.round(value * CENTS)
    return "${cents / CENTS}.${(cents % CENTS).toString().padStart(2, '0')}"
}

/** Throws a stable refusal when a model call would be refused: key, consent or limit. */
suspend fun ModelBook.ensureReady(provider: LlmProvider) {
    if (provider.requiresConsent) {
        if (!keyConfigured()) {
            throw LlmException(ErrorCode.PROVIDER_KEY_MISSING, "Configure a chave do OpenRouter em Configurações.")
        }
        if (!consentGiven(provider.name)) {
            throw LlmException(ErrorCode.CONSENT_REQUIRED, "Aceite o envio de trechos ao provedor em Configurações.")
        }
    }
    checkLimit()
}

private suspend fun ModelBook.checkLimit() {
    val limit = monthlyLimit()
    val spent = spentThisMonth()
    if (spent >= limit) {
        throw LlmException(
            ErrorCode.MONTHLY_LIMIT_REACHED,
            "Gasto de US$ ${twoDecimals(spent)} de US$ ${twoDecimals(limit)} em ${month()}.",
        )
    }
}

/** Wraps a provider: blocks without consent or over the monthly limit, and records the cost. */
class GuardedProvider(private val inner: LlmProvider, private val book: ModelBook) : LlmProvider {
    override val name get() = inner.name

    override val requiresConsent get() = inner.requiresConsent

    override suspend fun <T> complete(
        messages: List<Message>,
        schema: JsonObject,
        options: CompleteOptions,
        parse: (JsonElement) -> T,
    ): Completion<T> {
        if (inner.requiresConsent && !book.consentGiven(inner.name)) {
            throw LlmException(
                ErrorCode.CONSENT_REQUIRED,
                "Aceite o envio de trechos do material ao provedor antes de gerar conteúdo.",
            )
        }
        book.checkLimit()
        val completion = inner.complete(messages, schema, options, parse)
        val cost = book.record(inner.name, options.model, options.purpose ?: "generation", completion.usage)
        return Completion(completion.value, completion.usage.copy(costUsd = cost))
    }
}
