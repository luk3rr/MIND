/*
 * Filename: GuardedProviderTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.llm

import com.luk3rr.mind.core.contract.ErrorCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class FakeBook(
    var key: Boolean = true,
    var consent: Boolean = true,
    var limit: Double = 5.0,
    var spent: Double = 0.0,
) : ModelBook {
    val recorded = mutableListOf<Triple<String, String, Usage>>()

    override suspend fun keyConfigured() = key

    override suspend fun consentGiven(provider: String) = consent

    override suspend fun monthlyLimit() = limit

    override suspend fun spentThisMonth() = spent

    override fun month() = "2026-03"

    override suspend fun generationModel() = "m/gen"

    override suspend fun record(provider: String, model: String, purpose: String, usage: Usage): Double {
        recorded += Triple(model, purpose, usage)
        return usage.costUsd ?: 0.5
    }
}

internal class Echo(override val requiresConsent: Boolean = true, val usage: Usage = Usage(1, 2, null)) : LlmProvider {
    override val name = "echo"

    override suspend fun <T> complete(
        messages: List<Message>,
        schema: JsonObject,
        options: CompleteOptions,
        parse: (JsonElement) -> T,
    ) = Completion(parse(JsonObject(emptyMap())), usage)
}

class GuardedProviderTest {
    private suspend fun code(book: ModelBook, provider: LlmProvider = Echo()) =
        assertFailsWith<LlmException> { book.ensureReady(provider) }

    @Test
    fun aCallNeedsTheKeyTheConsentAndRoomUnderTheLimit() = runTest {
        assertEquals(ErrorCode.PROVIDER_KEY_MISSING, code(FakeBook(key = false)).code)
        assertEquals(ErrorCode.CONSENT_REQUIRED, code(FakeBook(consent = false)).code)
        val over = code(FakeBook(limit = 1.0, spent = 1.444))
        assertEquals(ErrorCode.MONTHLY_LIMIT_REACHED, over.code)
        assertEquals("Gasto de US$ 1.44 de US$ 1.00 em 2026-03.", over.message)
        FakeBook().ensureReady(Echo())
        FakeBook(key = false, consent = false).ensureReady(Echo(requiresConsent = false))
    }

    @Test
    fun theGuardRefusesWithoutConsentAndOverTheLimitAndRecordsTheCost() = runTest {
        val book = FakeBook()
        val guarded = GuardedProvider(Echo(), book)
        assertEquals("echo", guarded.name)
        val done = guarded.complete(emptyList(), JsonObject(emptyMap()), CompleteOptions("m/x", purpose = "assist")) {
            7
        }
        assertEquals(7, done.value)
        assertEquals(0.5, done.usage.costUsd)
        assertEquals(Triple("m/x", "assist", Usage(1, 2, null)), book.recorded.single())
        guarded.complete(emptyList(), JsonObject(emptyMap()), CompleteOptions("m/x")) { 1 }
        assertEquals("generation", book.recorded.last().second)

        book.consent = false
        assertEquals(
            ErrorCode.CONSENT_REQUIRED,
            assertFailsWith<LlmException> {
                guarded.complete(emptyList(), JsonObject(emptyMap()), CompleteOptions("m")) { 1 }
            }.code,
        )
        book.consent = true
        book.spent = 9.0
        assertEquals(
            ErrorCode.MONTHLY_LIMIT_REACHED,
            assertFailsWith<LlmException> {
                guarded.complete(emptyList(), JsonObject(emptyMap()), CompleteOptions("m")) { 1 }
            }.code,
        )
        assertEquals(2, book.recorded.size)
    }
}
