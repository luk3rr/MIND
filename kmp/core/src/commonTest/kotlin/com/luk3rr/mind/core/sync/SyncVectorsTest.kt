/*
 * Filename: SyncVectorsTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.contract.readFixture
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The static test vectors of docs/sync-protocol.md (`fixtures/sync/vectors.json`). */
class SyncVectorsTest {
    private val vectors = SyncJson.parseToJsonElement(readFixture("sync/vectors.json")).jsonObject

    private fun list(key: String): List<JsonObject> = (vectors.getValue(key) as JsonArray).map { it.jsonObject }

    private fun vector(value: kotlinx.serialization.json.JsonElement) =
        VersionVector(value.jsonObject.mapValues { it.value.jsonPrimitive.long })

    private fun decision(name: String) = SyncDecision.valueOf(name.uppercase())

    @Test
    fun `compares vectors as the vectors say`() {
        for (case in list("compare")) {
            val local = vector(case.getValue("local"))
            val remote = vector(case.getValue("remote"))
            val expected = decision(case.getValue("expected").jsonPrimitive.content)
            assertEquals(expected, local.compareTo(remote), case.getValue("name").jsonPrimitive.content)
        }
    }

    @Test
    fun `swapping the sides swaps local newer and remote newer`() {
        val swapped = mapOf(
            SyncDecision.EQUAL to SyncDecision.EQUAL,
            SyncDecision.CONFLICT to SyncDecision.CONFLICT,
            SyncDecision.LOCAL_NEWER to SyncDecision.REMOTE_NEWER,
            SyncDecision.REMOTE_NEWER to SyncDecision.LOCAL_NEWER,
        )
        for (case in list("compare")) {
            val expected = decision(case.getValue("expected").jsonPrimitive.content)
            val local = vector(case.getValue("local"))
            val remote = vector(case.getValue("remote"))
            assertEquals(swapped.getValue(expected), remote.compareTo(local))
        }
    }

    @Test
    fun `merges with the maximum of each counter`() {
        for (case in list("merge")) {
            val merged = vector(case.getValue("a")).merge(vector(case.getValue("b")))
            assertEquals(vector(case.getValue("expected")).normalized(), merged)
        }
    }

    @Test
    fun `bumps only the counter of the writing device`() {
        for (case in list("bump")) {
            val before = vector(case.getValue("vector"))
            val after = before.bump(case.getValue("device").jsonPrimitive.content)
            assertEquals(vector(case.getValue("expected")).normalized(), after)
            assertEquals(SyncDecision.LOCAL_NEWER, after.compareTo(before))
        }
    }

    @Test
    fun `writes the offers exactly as the vectors have them and reads them back`() {
        for (case in list("offers")) {
            val fields = case.getValue("offer").jsonObject
            val offer = PairingOffer(
                address = fields.getValue("a").jsonPrimitive.content,
                fingerprint = fields.getValue("f").jsonPrimitive.content,
                secret = fields.getValue("s").jsonPrimitive.content,
                deviceId = fields.getValue("d").jsonPrimitive.content,
                deviceName = fields.getValue("n").jsonPrimitive.content,
                expiresAtMs = fields.getValue("e").jsonPrimitive.long,
            )
            val text = case.getValue("text").jsonPrimitive.content
            val now = case.getValue("nowMs").jsonPrimitive.long
            assertEquals(text, offer.toText(), case.getValue("name").jsonPrimitive.content)
            assertEquals(OfferResult.Valid(offer), readPairingOffer(text, now))
        }
    }

    @Test
    fun `refuses the bad offers with the expected code`() {
        for (case in list("invalidOffers")) {
            val expected = SyncErrorCode.valueOf(case.getValue("expected").jsonPrimitive.content)
            val now = case.getValue("nowMs").jsonPrimitive.long
            val result = readPairingOffer(case.getValue("text").jsonPrimitive.content, now)
            assertEquals(OfferResult.Refused(expected), result, case.getValue("name").jsonPrimitive.content)
        }
    }

    @Test
    fun `every error code of the vectors exists`() {
        val codes = vectors.getValue("errorCodes").jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull }
        // SYNC_SETUP never travels: it is how the app says it cannot offer pairing yet
        assertEquals(codes.toSet(), (SyncErrorCode.entries - SyncErrorCode.SYNC_SETUP).map { it.name }.toSet())
        assertTrue(codes.isNotEmpty())
    }
}
