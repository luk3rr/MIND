/*
 * Filename: SqlSettings.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.CostRow
import com.luk3rr.mind.core.store.SettingsReads
import com.luk3rr.mind.core.store.SettingsWriter

/** The reads of the settings, the consent and the costs over `app.db`. */
internal class SqlSettingsReads(private val driver: SqlDriver) : SettingsReads {
    override suspend fun settingValues(): Map<String, String> = driver.rows("SELECT key, value FROM setting") {
        with(Columns(it)) { checkNotNull(text()) to checkNotNull(text()) }
    }.toMap()

    override suspend fun consentAt(provider: String): String? =
        driver.rows("SELECT accepted_at FROM consent WHERE provider = ?", listOf(provider)) { Columns(it).text() }
            .firstOrNull()

    override suspend fun priceModels(): List<String> =
        driver.rows("SELECT model FROM model_price ORDER BY model") { checkNotNull(Columns(it).text()) }

    override suspend fun modelPrice(model: String): Pair<Double, Double>? = driver.rows(
        "SELECT prompt_usd_per_token, completion_usd_per_token FROM model_price WHERE model = ?",
        listOf(model),
    ) { with(Columns(it)) { checkNotNull(real()) to checkNotNull(real()) } }.firstOrNull()

    override suspend fun costLines(start: String, end: String): List<CostRow> = driver.rows(
        "SELECT at, provider, model, purpose, prompt_tokens, completion_tokens, cost_usd FROM cost_ledger " +
            "WHERE at >= ? AND at < ? ORDER BY at DESC, id DESC",
        listOf(start, end),
    ) {
        with(Columns(it)) {
            CostRow(
                checkNotNull(text()),
                checkNotNull(text()),
                checkNotNull(text()),
                checkNotNull(text()),
                checkNotNull(int()),
                checkNotNull(int()),
                checkNotNull(real()),
            )
        }
    }
}

/** The writes of the settings over `app.db`, inside the transaction the store opens. */
internal class SqlSettingsWriter(private val driver: SqlDriver) : SettingsWriter {
    override fun saveSetting(key: String, value: String) {
        driver.run(
            "INSERT INTO setting (key, value) VALUES (?, ?) ON CONFLICT (key) DO UPDATE SET value = excluded.value",
            listOf(key, value),
        )
    }

    override fun insertCost(row: CostRow) {
        driver.run(
            "INSERT INTO cost_ledger (at, provider, model, purpose, prompt_tokens, completion_tokens, cost_usd) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
            listOf(row.at, row.provider, row.model, row.purpose, row.promptTokens, row.completionTokens, row.costUsd),
        )
    }

    override fun giveConsent(provider: String, at: String) {
        driver.run(
            "INSERT INTO consent (provider, accepted_at) VALUES (?, ?) ON CONFLICT DO NOTHING",
            listOf(provider, at),
        )
    }

    override fun revokeConsent(provider: String) {
        driver.run("DELETE FROM consent WHERE provider = ?", listOf(provider))
    }

    override fun savePrice(model: String, promptUsdPerToken: Double, completionUsdPerToken: Double, fetchedAt: String) {
        driver.run(
            "INSERT INTO model_price (model, prompt_usd_per_token, completion_usd_per_token, fetched_at) " +
                "VALUES (?, ?, ?, ?) ON CONFLICT (model) DO UPDATE SET " +
                "prompt_usd_per_token = excluded.prompt_usd_per_token, " +
                "completion_usd_per_token = excluded.completion_usd_per_token, fetched_at = excluded.fetched_at",
            listOf(model, promptUsdPerToken, completionUsdPerToken, fetchedAt),
        )
    }
}
