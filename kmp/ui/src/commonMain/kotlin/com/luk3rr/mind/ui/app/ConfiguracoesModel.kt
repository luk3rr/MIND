/*
 * Filename: ConfiguracoesModel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.CostInput
import com.luk3rr.mind.core.contract.CostOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SetConsentInput
import com.luk3rr.mind.core.contract.SettingsSaveInput
import com.luk3rr.mind.core.contract.SettingsView

private const val MONTHS = 12
private const val YEAR_CHARS = 4
private const val MONTH_START = 5
private const val CENTS = 100

/** The model of a month as the settings show it: "2026-03" to its year and number. */
private fun monthOf(text: String): Pair<Int, Int> = text.take(YEAR_CHARS).toInt() to text.drop(MONTH_START).toInt()

/** "Março de 2026" for "2026-03". */
internal fun monthLabel(text: String): String {
    val names = listOf(
        "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
        "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro",
    )
    val (year, month) = monthOf(text)
    return "${names[month - 1]} de $year"
}

/** "US$ 1,23" for 1.2345. */
internal fun dollars(value: Double): String {
    val cents = Math.round(value * 100)
    return "US$ ${cents / CENTS},${(cents % CENTS).toString().padStart(2, '0')}"
}

private const val CALLS_PER_PAGE = 15

/** The settings of the model provider: the key, the models, the consent and what each month cost. */
@Suppress("TooManyFunctions") // one small function per thing the person can do in the settings
class ConfiguracoesModel(private val core: CoreApi) {
    var view: SettingsView? by mutableStateOf(null)
        private set
    var cost: CostOutput? by mutableStateOf(null)
        private set
    val callsPosition = ListPosition(CALLS_PER_PAGE)

    /** The month the costs show, "2026-03"; starts at the current one. */
    var month: String? by mutableStateOf(null)
        private set
    var error: String? by mutableStateOf(null)
        private set
    var notice: String? by mutableStateOf(null)
        private set

    var apiKey by mutableStateOf("")
    var generationModel by mutableStateOf("")
    var judgeModel by mutableStateOf("")
    var analysisModel by mutableStateOf("")
    var limit by mutableStateOf("")

    suspend fun load() {
        when (val result = core.settings.get()) {
            is Result.Ok -> {
                view = result.data
                generationModel = result.data.generationModel
                judgeModel = result.data.judgeModel
                analysisModel = result.data.analysisModel
                limit = result.data.monthlyLimitUsd.toString().removeSuffix(".0")
                if (month == null) month = result.data.month
                error = null
            }

            is Result.Fail -> error = result.error.message
        }
        loadCost()
    }

    private suspend fun loadCost() {
        val (year, number) = monthOf(month ?: return)
        when (val result = core.settings.getCost(CostInput(year, number))) {
            is Result.Ok -> cost = result.data
            is Result.Fail -> error = result.error.message
        }
    }

    suspend fun previousMonth() = moveMonth(-1)

    suspend fun nextMonth() = moveMonth(1)

    private suspend fun moveMonth(step: Int) {
        val (year, number) = monthOf(month ?: return)
        val index = year * MONTHS + (number - 1) + step
        month = "%04d-%02d".format(index / MONTHS, index % MONTHS + 1)
        callsPosition.reset()
        loadCost()
    }

    /** Saves the models and the monthly limit; the message says why it was refused. */
    suspend fun saveModels() {
        provider(null)?.let { change(it, "Configurações salvas.") }
    }

    /** Saves the models, the limit and the key when one was typed, all at once; `true` when saved. */
    suspend fun saveProvider(): Boolean {
        val input = provider(apiKey.takeIf { it.isNotBlank() }) ?: return false
        change(input, "Configurações salvas.")
        if (error == null) apiKey = ""
        return error == null
    }

    private fun provider(key: String?): SettingsSaveInput? {
        val number = limit.trim().replace(',', '.').toDoubleOrNull()
        if (number == null) {
            error = "Informe o limite mensal como um número."
            return null
        }
        return SettingsSaveInput(
            apiKey = key,
            generationModel = generationModel,
            judgeModel = judgeModel,
            analysisModel = analysisModel,
            monthlyLimitUsd = number,
        )
    }

    suspend fun saveKey() {
        if (apiKey.isBlank()) {
            error = "Cole a chave do OpenRouter."
            return
        }
        change(SettingsSaveInput(apiKey = apiKey), "Chave salva.")
        if (error == null) apiKey = ""
    }

    private suspend fun change(input: SettingsSaveInput, done: String) {
        when (val result = core.settings.save(input)) {
            is Result.Ok -> {
                notice = done
                error = null
                load()
            }

            is Result.Fail -> {
                error = result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
                notice = null
            }
        }
    }

    suspend fun clearKey() {
        when (val result = core.settings.clearKey()) {
            is Result.Ok -> {
                notice = "Chave removida."
                load()
            }

            is Result.Fail -> error = result.error.message
        }
    }

    suspend fun setConsent(given: Boolean) {
        when (val result = core.settings.setConsent(SetConsentInput(given))) {
            is Result.Ok -> load()
            is Result.Fail -> error = result.error.message
        }
    }

    suspend fun testConnection() {
        when (val result = core.settings.testConnection()) {
            is Result.Ok -> {
                if (result.data.ok) notice = result.data.message else error = result.data.message
                if (result.data.ok) error = null else notice = null
            }

            is Result.Fail -> error = result.error.message
        }
    }

    suspend fun refreshModels() {
        when (val result = core.settings.refreshModels()) {
            is Result.Ok -> {
                if (result.data.refreshed) {
                    notice = "Lista de modelos atualizada."
                } else {
                    error =
                        "Não foi possível atualizar a lista."
                }
                load()
            }

            is Result.Fail -> error = result.error.message
        }
    }
}
