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
import kotlinx.serialization.json.int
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
    fun `the protocol version and the databases that go to every device are the ones of the vectors`() {
        assertEquals(SYNC_PROTOCOL, vectors.getValue("protocol").jsonPrimitive.int)
        val shared = vectors.getValue("sharedSyncIds").jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf(PLANNING_SYNC_ID, COLLECTIONS_SYNC_ID), shared)
    }

    @Test
    fun `every error code of the vectors exists`() {
        val codes = vectors.getValue("errorCodes").jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull }
        // SYNC_SETUP never travels: it is how the app says it cannot offer pairing yet
        assertEquals(codes.toSet(), (SyncErrorCode.entries - SyncErrorCode.SYNC_SETUP).map { it.name }.toSet())
        assertTrue(codes.isNotEmpty())
    }

    @Test
    fun `only the paths of the vectors that have the shape of an original are written or deleted`() {
        val paths = vectors.getValue("originalPaths").jsonObject
        val valid = paths.getValue("valid").jsonArray.map { it.jsonPrimitive.content }
        val invalid = paths.getValue("invalid").jsonArray.map { it.jsonPrimitive.content }
        valid.forEach { assertTrue(isOriginalPath(it), it) }
        invalid.forEach { assertTrue(!isOriginalPath(it), it) }
    }
}
