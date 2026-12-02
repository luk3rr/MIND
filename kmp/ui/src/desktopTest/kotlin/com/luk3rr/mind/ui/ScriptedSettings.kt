/*
 * Filename: ScriptedSettings.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.SettingsApi
import com.luk3rr.mind.core.contract.ConnectionResult
import com.luk3rr.mind.core.contract.CostInput
import com.luk3rr.mind.core.contract.CostLine
import com.luk3rr.mind.core.contract.CostOutput
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.KeySource
import com.luk3rr.mind.core.contract.ModelsRefreshed
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SetConsentInput
import com.luk3rr.mind.core.contract.SettingsSaveInput
import com.luk3rr.mind.core.contract.SettingsView
import com.luk3rr.mind.core.contract.fail

/** Settings that answer from memory and remember what they were asked. */
class ScriptedSettings(
    var keySource: KeySource? = null,
    var consentAt: String? = null,
    var connection: ConnectionResult = ConnectionResult(true, "Conexão com o OpenRouter funcionando."),
) : SettingsApi {
    val calls = mutableListOf<String>()
    var generation = "anthropic/claude-haiku-5.5"
    var limit = 5.0
    var known = listOf("anthropic/claude-haiku-5.5", "anthropic/claude-sonnet-5.5")

    private val lines = mapOf(
        "2026-03" to listOf(
            CostLine(
                "2026-03-10T10:00:00.000Z",
                "openrouter",
                "anthropic/claude-sonnet-5.5",
                "judge",
                3000,
                100,
                1.125,
            ),
            CostLine(
                "2026-03-01T00:00:00.000Z",
                "openrouter",
                "anthropic/claude-haiku-5.5",
                "generation",
                2000,
                400,
                0.25,
            ),
        ),
    )

    override suspend fun get(): Result<SettingsView> = Result.Ok(
        SettingsView(
            "openrouter", generation, "anthropic/claude-sonnet-5.5", "anthropic/claude-haiku-5.5", limit,
            keySource != null, keySource, consentAt != null, consentAt, 1.375, "2026-03", known,
        ),
    )

    override suspend fun save(input: SettingsSaveInput): Result<EmptyOutput> {
        calls += "save:${input.apiKey}:${input.generationModel}:${input.monthlyLimitUsd}"
        if (input.generationModel == "dois nomes") {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                "Configurações inválidas.",
                listOf(
                    com.luk3rr.mind.core.contract.FieldError("generationModel", "Informe o identificador do modelo."),
                ),
            )
        }
        input.apiKey?.let { keySource = KeySource.STORED }
        input.generationModel?.let { generation = it }
        input.monthlyLimitUsd?.let { limit = it }
        return Result.Ok(EmptyOutput())
    }

    override suspend fun clearKey(): Result<EmptyOutput> {
        calls += "clearKey"
        keySource = null
        return Result.Ok(EmptyOutput())
    }

    override suspend fun setConsent(input: SetConsentInput): Result<EmptyOutput> {
        calls += "consent:${input.given}"
        consentAt = if (input.given) "2026-03-15T12:11:00.000Z" else null
        return Result.Ok(EmptyOutput())
    }

    override suspend fun getCost(input: CostInput): Result<CostOutput> {
        val month = "%04d-%02d".format(input.year, input.month)
        val found = lines[month].orEmpty()
        return Result.Ok(CostOutput(found.sumOf { it.costUsd }, found))
    }

    override suspend fun refreshModels(): Result<ModelsRefreshed> {
        calls += "refresh"
        known = known + "openai/gpt-5"
        return Result.Ok(ModelsRefreshed(true))
    }

    override suspend fun testConnection(): Result<ConnectionResult> {
        calls += "test"
        return Result.Ok(connection)
    }
}
