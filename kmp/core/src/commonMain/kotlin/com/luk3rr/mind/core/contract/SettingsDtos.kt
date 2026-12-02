/*
 * Filename: contract/SettingsDtos.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private const val MAX_MODEL = 200
private const val MAX_KEY = 500
private const val FIRST_YEAR = 2000
private const val LAST_YEAR = 3000
private const val MONTHS = 12

/** Where the provider key comes from. */
@Serializable
enum class KeySource {
    @SerialName("environment")
    ENVIRONMENT,

    @SerialName("stored")
    STORED,
}

/** `settings:get` answer: what can be configured about the provider, without the key itself. */
@Serializable
data class SettingsView(
    val provider: String,
    val generationModel: String,
    val judgeModel: String,
    val analysisModel: String,
    val monthlyLimitUsd: Double,
    val keyConfigured: Boolean,
    val keySource: KeySource?,
    val consentGiven: Boolean,
    val consentAcceptedAt: String?,
    val spentThisMonth: Double,
    val month: String,
    val knownModels: List<String>,
)

/** `settings:save` input: only what is given changes; a blank [apiKey] leaves the stored key alone. */
@Serializable
data class SettingsSaveInput(
    val apiKey: String? = null,
    val generationModel: String? = null,
    val judgeModel: String? = null,
    val analysisModel: String? = null,
    val monthlyLimitUsd: Double? = null,
) {
    init {
        require(apiKey == null || apiKey.length <= MAX_KEY) { "apiKey is at most $MAX_KEY characters" }
        require(listOfNotNull(generationModel, judgeModel, analysisModel).all { it.length <= MAX_MODEL }) {
            "a model is at most $MAX_MODEL characters"
        }
    }
}

/** `settings:setConsent` input. */
@Serializable
data class SetConsentInput(val given: Boolean)

/** `settings:getCost` input. */
@Serializable
data class CostInput(val year: Int, val month: Int) {
    init {
        require(year in FIRST_YEAR..LAST_YEAR) { "years are $FIRST_YEAR to $LAST_YEAR" }
        require(month in 1..MONTHS) { "months are 1 to $MONTHS" }
    }
}

/** One call to the model that was paid for. */
@Serializable
data class CostLine(
    val at: String,
    val provider: String,
    val model: String,
    val purpose: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val costUsd: Double,
)

/** `settings:getCost` answer. */
@Serializable
data class CostOutput(val total: Double, val lines: List<CostLine>)

/** `settings:refreshModels` answer. */
@Serializable
data class ModelsRefreshed(val refreshed: Boolean)

/** `settings:testConnection` answer; the message is for the person. */
@Serializable
data class ConnectionResult(val ok: Boolean, val message: String)
