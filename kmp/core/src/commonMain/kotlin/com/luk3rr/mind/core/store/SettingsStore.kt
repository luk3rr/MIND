/*
 * Filename: store/SettingsStore.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** A row of `cost_ledger`. */
data class CostRow(
    val at: String,
    val provider: String,
    val model: String,
    val purpose: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val costUsd: Double,
)

/** The reads of the settings, the consent and the costs in `app.db`; the defaults are for stores that hold none. */
interface SettingsReads {
    /** The rows of `setting`, by key. */
    suspend fun settingValues(): Map<String, String> = emptyMap()

    /** When the consent of [provider] was given, or `null`. */
    suspend fun consentAt(provider: String): String? = null

    /** The models whose price is known, by name. */
    suspend fun priceModels(): List<String> = emptyList()

    /** The price of a model per token: prompt and completion, or `null` when it is not known. */
    suspend fun modelPrice(model: String): Pair<Double, Double>? = null

    /** The costs with `at` from [start] (included) to [end] (excluded), newest first. */
    suspend fun costLines(start: String, end: String): List<CostRow> = emptyList()
}

/** The writes of the settings, inside the transaction the store opens. */
interface SettingsWriter {
    fun saveSetting(key: String, value: String): Unit = error("not supported")

    /** Records the consent; one that is already given keeps its date. */
    fun giveConsent(provider: String, at: String): Unit = error("not supported")

    fun revokeConsent(provider: String): Unit = error("not supported")

    /** Adds one paid call to the ledger of costs. */
    fun insertCost(row: CostRow): Unit = error("not supported")

    /** Adds or replaces the price of a model. */
    fun savePrice(model: String, promptUsdPerToken: Double, completionUsdPerToken: Double, fetchedAt: String): Unit =
        error("not supported")
}
