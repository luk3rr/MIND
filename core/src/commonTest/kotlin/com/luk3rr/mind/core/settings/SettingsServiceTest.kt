/*
 * Filename: SettingsServiceTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.settings

import com.luk3rr.mind.core.contract.ConnectionResult
import com.luk3rr.mind.core.contract.CostInput
import com.luk3rr.mind.core.contract.KeySource
import com.luk3rr.mind.core.contract.ModelsRefreshed
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SetConsentInput
import com.luk3rr.mind.core.contract.SettingsSaveInput
import com.luk3rr.mind.core.contract.SettingsView
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.AppWriter
import com.luk3rr.mind.core.store.CostRow
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.text.dollars
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 1_773_576_000_000L // 2026-03-15T12:00:00Z
private const val TINY_CALLS = 3
private const val TOLERANCE = 1e-12

/** `app.db` in memory: the settings, the consent, the prices and the costs. */
private class MemoryApp : AppWritableStore {
    val settings = linkedMapOf<String, String>()
    val consent = linkedMapOf<String, String>()
    val prices = sortedMapOf<String, Triple<Double, Double, String>>()
    val costs = mutableListOf<CostRow>()

    override suspend fun workspaces(): List<WorkspaceRow> = emptyList()

    override suspend fun nameKeyTaken(key: String, exceptId: Int?) = false

    override suspend fun appliedMigrations(): List<String> = emptyList()

    override suspend fun settingValues(): Map<String, String> = settings.toMap()

    override suspend fun consentAt(provider: String) = consent[provider]

    override suspend fun priceModels() = prices.keys.toList()

    override suspend fun costLines(start: String, end: String) =
        costs.filter { it.at >= start && it.at < end }.sortedByDescending { it.at }

    override suspend fun <T> write(block: AppWriter.() -> T): T = writer.block()

    private val writer = object : AppWriter {
        override fun insertWorkspace(name: String, nameKey: String, folder: String, createdAt: String) = 1

        override fun archiveWorkspace(id: Int, at: String?) = Unit

        override fun renameWorkspace(id: Int, name: String, nameKey: String) = Unit

        override fun deleteWorkspace(id: Int) = Unit

        override fun saveSetting(key: String, value: String) {
            settings[key] = value
        }

        override fun giveConsent(provider: String, at: String) {
            consent.putIfAbsent(provider, at)
        }

        override fun revokeConsent(provider: String) {
            consent.remove(provider)
        }

        override fun savePrice(
            model: String,
            promptUsdPerToken: Double,
            completionUsdPerToken: Double,
            fetchedAt: String,
        ) {
            prices[model] = Triple(promptUsdPerToken, completionUsdPerToken, fetchedAt)
        }
    }

    override fun close() = Unit
}

private class MemoryKeys(var env: String? = null) : KeyStore {
    var stored: String? = null

    override fun apiKey() = env ?: stored

    override fun source() = when {
        env != null -> KeySource.ENVIRONMENT
        stored != null -> KeySource.STORED
        else -> null
    }

    override fun save(key: String) {
        stored = key
    }

    override fun clear() {
        stored = null
    }
}

private class Answers(val status: Int = 200, val body: String = "{}", val fails: Boolean = false) : HttpFetch {
    val asked = mutableListOf<String>()

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Int): HttpReply {
        asked += url + " " + headers["Authorization"]
        if (fails) error("no network")
        return HttpReply(status, body)
    }
}

class SettingsServiceTest {
    private val app = MemoryApp()
    private val keys = MemoryKeys()

    private fun service(http: HttpFetch = HttpFetch.None) = SettingsService(keys, http, "https://example.test", { NOW })

    @Test
    fun theDefaultsShowUntilSomethingIsSavedAndTheMonthComesFromTheClock() = runTest {
        val view = assertIs<Result.Ok<SettingsView>>(service().get(app)).data
        assertEquals("anthropic/claude-haiku-5.5", view.generationModel)
        assertEquals(5.0, view.monthlyLimitUsd)
        assertEquals("2026-03", view.month)
        assertFalse(view.keyConfigured)
        assertFalse(view.consentGiven)
    }

    @Test
    fun savingChangesOnlyWhatIsGivenAndTrimsTheModels() = runTest {
        val saved = service().save(app, SettingsSaveInput(generationModel = " openai/gpt-5 ", monthlyLimitUsd = 12.5))
        assertIs<Result.Ok<*>>(saved)
        assertEquals(mapOf("generation_model" to "openai/gpt-5", "monthly_limit_usd" to "12.5"), app.settings)
        assertEquals(12.5, assertIs<Result.Ok<SettingsView>>(service().get(app)).data.monthlyLimitUsd)
        service().save(app, SettingsSaveInput(monthlyLimitUsd = 5.0))
        assertEquals("5", app.settings["monthly_limit_usd"])
    }

    @Test
    fun aWrongFieldRefusesEverythingAndNothingIsWritten() = runTest {
        for (input in listOf(
            SettingsSaveInput(generationModel = "dois nomes"),
            SettingsSaveInput(judgeModel = ""),
            SettingsSaveInput(monthlyLimitUsd = 0.0),
            SettingsSaveInput(monthlyLimitUsd = 20_000.0),
            SettingsSaveInput(monthlyLimitUsd = Double.NaN),
        )) {
            val refused = assertIs<Result.Fail>(service().save(app, input))
            assertEquals("Configurações inválidas.", refused.error.message)
        }
        val both =
            assertIs<Result.Fail>(
                service().save(app, SettingsSaveInput(generationModel = "a b", monthlyLimitUsd = -1.0)),
            )
        assertEquals(2, both.error.fields?.size)
        assertTrue(app.settings.isEmpty())
    }

    @Test
    fun aKeyIsTrimmedStoredAndRemovedAndASpaceInsideIsRefused() = runTest {
        assertIs<Result.Ok<*>>(service().save(app, SettingsSaveInput(apiKey = "  sk-or-1  ")))
        assertEquals("sk-or-1", keys.stored)
        assertIs<Result.Ok<*>>(service().save(app, SettingsSaveInput(apiKey = "   ")))
        assertEquals("sk-or-1", keys.stored)
        val refused = assertIs<Result.Fail>(service().save(app, SettingsSaveInput(apiKey = "duas palavras")))
        assertEquals("apiKey", refused.error.fields?.single()?.field)
        assertEquals("sk-or-1", keys.stored)
        assertTrue(assertIs<Result.Ok<SettingsView>>(service().get(app)).data.keyConfigured)
        service().clearKey()
        assertNull(keys.stored)
    }

    @Test
    fun theConsentIsGivenOnceAndTakenBack() = runTest {
        service().setConsent(app, SetConsentInput(true))
        val first = app.consent.getValue("openrouter")
        assertEquals("2026-03-15T12:00:00.000Z", first)
        service().setConsent(app, SetConsentInput(true))
        assertEquals(first, app.consent["openrouter"])
        assertTrue(assertIs<Result.Ok<SettingsView>>(service().get(app)).data.consentGiven)
        service().setConsent(app, SetConsentInput(false))
        assertTrue(app.consent.isEmpty())
    }

    @Test
    fun theCostsOfAMonthStopAtItsFirstAndLastInstant() = runTest {
        fun line(at: String, cost: Double) = CostRow(at, "openrouter", "m", "generation", 1, 1, cost)
        app.costs += listOf(
            line("2026-02-28T23:59:59.999Z", 1.0),
            line("2026-03-01T00:00:00.000Z", 2.0),
            line("2026-03-31T23:59:59.999Z", 4.0),
            line("2026-04-01T00:00:00.000Z", 8.0),
        )
        val march = assertIs<Result.Ok<com.luk3rr.mind.core.contract.CostOutput>>(
            service().cost(app, CostInput(2026, 3)),
        ).data
        assertEquals(6.0, march.total)
        assertEquals("2026-03-31T23:59:59.999Z", march.lines.first().at)
        assertEquals(6.0, assertIs<Result.Ok<SettingsView>>(service().get(app)).data.spentThisMonth)
        assertEquals("2027-01-01T00:00:00.000Z", monthBounds(2026, 12).second)
    }

    @Test
    fun costsUnderACentAddUpBeforeAnyRounding() = runTest {
        app.costs += List(TINY_CALLS) { CostRow("2026-03-10T10:00:00.000Z", "openrouter", "m", "judge", 1, 1, 0.004) }
        val march = assertIs<Result.Ok<com.luk3rr.mind.core.contract.CostOutput>>(
            service().cost(app, CostInput(2026, 3)),
        ).data
        // Rounded to cents one by one they would add up to zero.
        assertEquals("US$ 0,01", dollars(march.total))
        assertEquals(TINY_CALLS * 0.004, march.total, TOLERANCE)
    }

    @Test
    fun theConnectionTestAsksOnlyWithTheKeyAndSaysWhatHappened() = runTest {
        suspend fun answer(http: HttpFetch = HttpFetch.None) =
            assertIs<Result.Ok<ConnectionResult>>(service(http).testConnection()).data
        assertEquals("Nenhuma chave configurada.", answer().message)
        keys.stored = "sk-or-1"
        val ok = Answers()
        assertTrue(answer(ok).ok)
        assertEquals(listOf("https://example.test/auth/key Bearer sk-or-1"), ok.asked)
        for ((status, text) in listOf(401 to "recusou", 403 to "recusou", 500 to "erro 500")) {
            val result = answer(Answers(status))
            assertTrue(text in result.message, text)
            assertFalse(result.ok)
        }
        assertTrue("rede" in answer(Answers(fails = true)).message)
    }

    @Test
    fun theCatalogKeepsTheModelsThatHaveAPriceAndRefusesABadAnswer() = runTest {
        suspend fun refreshed(http: HttpFetch) =
            assertIs<Result.Ok<ModelsRefreshed>>(service(http).refreshModels(app)).data.refreshed
        val body = """{"data":[{"id":"b/m","pricing":{"prompt":"0.5","completion":"1"}},{"id":"x"},""" +
            """{"id":"y","pricing":{"prompt":"?","completion":"1"}}]}"""
        assertTrue(refreshed(Answers(body = body)))
        assertEquals(listOf("b/m"), app.prices.keys.toList())
        for (answer in listOf(
            Answers(503),
            Answers(body = "[]"),
            Answers(body = "não é json"),
            Answers(fails = true),
        )) {
            assertFalse(refreshed(answer))
        }
    }
}
