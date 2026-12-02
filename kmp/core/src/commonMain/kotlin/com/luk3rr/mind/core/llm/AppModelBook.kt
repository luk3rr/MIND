/*
 * Filename: llm/AppModelBook.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.llm

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.settings.KeyStore
import com.luk3rr.mind.core.settings.monthBounds
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.CostRow
import com.luk3rr.mind.core.workspaces.WorkspaceRegistry

private const val PROVIDER = "openrouter"
private const val DEFAULT_LIMIT = 5.0
private const val DEFAULT_GENERATION = "anthropic/claude-haiku-5.5"
private const val DEFAULT_ANALYSIS = "anthropic/claude-haiku-5.5"
private const val DEFAULT_JUDGE = "anthropic/claude-sonnet-5.5"
private const val CHARS_PER_TOKEN = 4
private const val MONTH_CHARS = 7
private const val YEAR_CHARS = 4

/** The consent, the limit, the costs and the models of `app.db`, as the guard of the model layer reads them. */
@Suppress("TooManyFunctions") // One reader per answer the guard of the model layer asks for.
internal class AppModelBook(
    private val stores: OpenWorkspaces,
    private val registry: WorkspaceRegistry,
    private val keys: KeyStore,
    private val nowMs: () -> Long,
) : ModelBook {
    private suspend fun <T> read(block: suspend (AppStore) -> T): T = block(stores.appStore())

    private suspend fun settings() = read { it.settingValues() }

    override suspend fun keyConfigured() = keys.apiKey() != null

    override suspend fun consentGiven(provider: String) = read { it.consentAt(provider) } != null

    override suspend fun monthlyLimit() = settings()["monthly_limit_usd"]?.toDoubleOrNull() ?: DEFAULT_LIMIT

    override fun month() = Iso.format(nowMs()).take(MONTH_CHARS)

    override suspend fun spentThisMonth(): Double {
        val month = month()
        val (start, end) = monthBounds(month.take(YEAR_CHARS).toInt(), month.drop(YEAR_CHARS + 1).toInt())
        return read { it.costLines(start, end) }.sumOf { it.costUsd }
    }

    override suspend fun generationModel() = settings()["generation_model"] ?: DEFAULT_GENERATION

    override suspend fun analysisModel() = settings()["analysis_model"] ?: DEFAULT_ANALYSIS

    override suspend fun judgeModel() = settings()["judge_model"] ?: DEFAULT_JUDGE

    override suspend fun estimate(model: String, promptChars: Int, maxCompletionTokens: Int): Double? =
        read { it.modelPrice(model) }?.let { (prompt, completion) ->
            (promptChars + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN * prompt + maxCompletionTokens * completion
        }

    override suspend fun record(provider: String, model: String, purpose: String, usage: Usage): Double {
        val cost = usage.costUsd ?: read { it.modelPrice(model) }?.let { (prompt, completion) ->
            usage.promptTokens * prompt + usage.completionTokens * completion
        } ?: 0.0
        val row =
            CostRow(Iso.format(nowMs()), provider, model, purpose, usage.promptTokens, usage.completionTokens, cost)
        registry.changing {
            it.write { insertCost(row) }
            Result.Ok(Unit)
        }
        return cost
    }
}
