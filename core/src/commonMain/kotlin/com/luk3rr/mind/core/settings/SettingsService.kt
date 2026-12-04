/*
 * Filename: settings/SettingsService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.settings

import com.luk3rr.mind.core.contract.ConnectionResult
import com.luk3rr.mind.core.contract.CostInput
import com.luk3rr.mind.core.contract.CostLine
import com.luk3rr.mind.core.contract.CostOutput
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.ModelsRefreshed
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SetConsentInput
import com.luk3rr.mind.core.contract.SettingsSaveInput
import com.luk3rr.mind.core.contract.SettingsView
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.text.isJsSpace
import com.luk3rr.mind.core.text.trimJs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

const val OPENROUTER_URL = "https://openrouter.ai/api/v1"
private const val PROVIDER = "openrouter"
private val MODEL_PATTERN = Regex("^[A-Za-z0-9_.\\-:/]{1,128}$")
private const val MAX_MONTHLY_LIMIT = 10_000.0
private const val DEFAULT_LIMIT = 5.0
private const val DEFAULT_GENERATION = "anthropic/claude-haiku-5.5"
private const val DEFAULT_JUDGE = "anthropic/claude-sonnet-5.5"
private const val DEFAULT_ANALYSIS = "anthropic/claude-haiku-5.5"
private const val TIMEOUT_MS = 15_000
private const val MONTH_CHARS = 7
private const val YEAR_CHARS = 4
private const val MONTHS = 12

private fun invalid(vararg fields: FieldError) =
    fail(ErrorCode.VALIDATION_ERROR, "Configurações inválidas.", fields.toList())

/** The first and the last instant of a calendar month, UTC, as the ISO texts the ledger compares. */
internal fun monthBounds(year: Int, month: Int): Pair<String, String> {
    fun first(y: Int, m: Int) = "%04d-%02d-01T00:00:00.000Z".format(y, m)
    return first(year, month) to if (month == MONTHS) first(year + 1, 1) else first(year, month + 1)
}

/** The settings of the model provider, the consent to send excerpts to it and what it cost. */
internal class SettingsService(
    private val keys: KeyStore,
    private val http: HttpFetch,
    private val baseUrl: String,
    private val nowMs: () -> Long,
) {
    suspend fun get(store: AppStore): Result<SettingsView> {
        val stored = store.settingValues()
        val provider = stored["provider"] ?: PROVIDER
        val month = Iso.format(nowMs()).take(MONTH_CHARS)
        val (start, end) = monthBounds(month.take(YEAR_CHARS).toInt(), month.drop(YEAR_CHARS + 1).toInt())
        val consent = store.consentAt(provider)
        return Result.Ok(
            SettingsView(
                provider = provider,
                generationModel = stored["generation_model"] ?: DEFAULT_GENERATION,
                judgeModel = stored["judge_model"] ?: DEFAULT_JUDGE,
                analysisModel = stored["analysis_model"] ?: DEFAULT_ANALYSIS,
                monthlyLimitUsd = stored["monthly_limit_usd"]?.toDoubleOrNull() ?: DEFAULT_LIMIT,
                keyConfigured = keys.apiKey() != null,
                keySource = keys.source(),
                consentGiven = consent != null,
                consentAcceptedAt = consent,
                spentThisMonth = store.costLines(start, end).sumOf { it.costUsd },
                month = month,
                knownModels = store.priceModels(),
            ),
        )
    }

    /** The settings that changed, or the fields that are wrong; nothing is written when any field is wrong. */
    private fun changes(input: SettingsSaveInput): Pair<Map<String, String>, List<FieldError>> {
        val changes = LinkedHashMap<String, String>()
        val errors = mutableListOf<FieldError>()
        for ((field, key, value) in listOf(
            Triple("generationModel", "generation_model", input.generationModel),
            Triple("judgeModel", "judge_model", input.judgeModel),
            Triple("analysisModel", "analysis_model", input.analysisModel),
        )) {
            if (value == null) continue
            if (MODEL_PATTERN.matches(trimJs(value))) {
                changes[key] = trimJs(value)
            } else {
                errors += FieldError(field, "Informe o identificador do modelo.")
            }
        }
        input.monthlyLimitUsd?.let { limit ->
            if (limit.isFinite() && limit > 0 && limit <= MAX_MONTHLY_LIMIT) {
                changes["monthly_limit_usd"] = jsNumber(limit)
            } else {
                errors += FieldError("monthlyLimitUsd", "Informe um valor maior que zero.")
            }
        }
        return changes to errors
    }

    /** The refusal of a key the person typed, or `null` when it can be stored (a blank key is not stored at all). */
    private fun keyProblem(key: String): Result.Fail? = if (key.any { isJsSpace(it) }) {
        fail(
            ErrorCode.VALIDATION_ERROR,
            "A chave de API não pode ser vazia nem conter espaços.",
            listOf(FieldError("apiKey", "Informe uma chave sem espaços.")),
        )
    } else {
        null
    }

    suspend fun save(store: AppWritableStore, input: SettingsSaveInput): Result<EmptyOutput> {
        val (changes, errors) = changes(input)
        val key = input.apiKey?.let { trimJs(it) }.orEmpty()
        val refused = if (errors.isNotEmpty()) invalid(*errors.toTypedArray()) else null
        if (refused == null) store.write { changes.forEach { (name, value) -> saveSetting(name, value) } }
        val problem = refused ?: if (key.isEmpty()) null else keyProblem(key)
        if (problem == null && key.isNotEmpty()) keys.save(key)
        return problem ?: Result.Ok(EmptyOutput())
    }

    fun clearKey(): Result<EmptyOutput> {
        keys.clear()
        return Result.Ok(EmptyOutput())
    }

    suspend fun setConsent(store: AppWritableStore, input: SetConsentInput): Result<EmptyOutput> {
        val provider = store.settingValues()["provider"] ?: PROVIDER
        val now = Iso.format(nowMs())
        store.write { if (input.given) giveConsent(provider, now) else revokeConsent(provider) }
        return Result.Ok(EmptyOutput())
    }

    suspend fun cost(store: AppStore, input: CostInput): Result<CostOutput> {
        val (start, end) = monthBounds(input.year, input.month)
        val lines = store.costLines(start, end)
        return Result.Ok(
            CostOutput(
                lines.sumOf { it.costUsd },
                lines.map {
                    CostLine(it.at, it.provider, it.model, it.purpose, it.promptTokens, it.completionTokens, it.costUsd)
                },
            ),
        )
    }

    /** Asks the provider who the key belongs to; only the key is sent, so it needs no consent. Never fails. */
    suspend fun testConnection(): Result<ConnectionResult> {
        val key = keys.apiKey() ?: return Result.Ok(ConnectionResult(false, "Nenhuma chave configurada."))
        return Result.Ok(
            try {
                val reply = http.get("$baseUrl/auth/key", mapOf("Authorization" to "Bearer $key"), TIMEOUT_MS)
                when (reply.status) {
                    in OK_RANGE -> ConnectionResult(true, "Conexão com o OpenRouter funcionando.")

                    UNAUTHORIZED, FORBIDDEN ->
                        ConnectionResult(false, "O OpenRouter recusou a chave. Confira se ela está correta.")

                    else -> ConnectionResult(false, "O OpenRouter respondeu com o erro ${reply.status}.")
                }
            } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
                ConnectionResult(false, "Não foi possível falar com o OpenRouter. Verifique a rede.")
            },
        )
    }

    /** The prices in the body of the catalog, per token; entries without prices are left out. */
    private fun prices(body: String): List<Triple<String, Double, Double>>? {
        val data = (Json.parseToJsonElement(body).jsonObject["data"] as? JsonArray) ?: return null
        return data.mapNotNull { entry ->
            val obj = entry as? JsonObject
            val pricing = obj?.get("pricing") as? JsonObject
            val prompt = (pricing?.get("prompt") as? JsonPrimitive)?.doubleOrNull
            val completion = (pricing?.get("completion") as? JsonPrimitive)?.doubleOrNull
            val id = (obj?.get("id") as? JsonPrimitive)?.content
            if (prompt == null || completion == null || id == null) null else Triple(id, prompt, completion)
        }
    }

    /** Fetches the public catalog of prices and keeps them; `false` when it could not be fetched. */
    suspend fun refreshModels(store: AppWritableStore): Result<ModelsRefreshed> {
        val found = try {
            val reply = http.get("$baseUrl/models", emptyMap(), TIMEOUT_MS)
            if (reply.status in OK_RANGE) prices(reply.body) else null
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            null
        }
        val at = Iso.format(nowMs())
        found?.let { rows ->
            store.write { rows.forEach { (id, prompt, completion) -> savePrice(id, prompt, completion, at) } }
        }
        return Result.Ok(ModelsRefreshed(found != null))
    }

    private companion object {
        val OK_RANGE = 200..299
        const val UNAUTHORIZED = 401
        const val FORBIDDEN = 403
    }
}

/** A number the way JavaScript's `String(number)` writes it: no `.0` for whole numbers. */
private fun jsNumber(value: Double): String = if (value == kotlin.math.floor(value) &&
    kotlin.math.abs(value) < MAX_PLAIN
) {
    value.toLong().toString()
} else {
    value.toString()
}

private const val MAX_PLAIN = 1e15
