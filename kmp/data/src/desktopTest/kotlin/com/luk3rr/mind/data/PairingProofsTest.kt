/*
 * Filename: PairingProofsTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.PROOF_CLIENT
import com.luk3rr.mind.core.sync.PROOF_SERVER
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PairingProofsTest {
    @Test
    fun theProofsAreTheOnesOfTheStaticVectors() {
        val vectors = Json.parseToJsonElement(fixtureText("sync/vectors.json")).jsonObject
        for (case in vectors.getValue("pairingProofs").jsonArray) {
            val fields = case.jsonObject
            val secret = fields.getValue("secret").jsonPrimitive.content
            val server = fields.getValue("serverFingerprint").jsonPrimitive.content
            val client = fields.getValue("clientFingerprint").jsonPrimitive.content
            assertEquals(
                fields.getValue("client").jsonPrimitive.content,
                HmacPairingProofs.proof(secret, server, client, PROOF_CLIENT),
            )
            assertEquals(
                fields.getValue("server").jsonPrimitive.content,
                HmacPairingProofs.proof(secret, server, client, PROOF_SERVER),
            )
        }
    }

    @Test
    fun aProofIsBoundToTheRoleAndToBothCertificates() {
        val client = HmacPairingProofs.proof("K7QDM2PX9WTF", "s".repeat(64), "c".repeat(64), PROOF_CLIENT)
        assertNotEquals(client, HmacPairingProofs.proof("K7QDM2PX9WTF", "s".repeat(64), "c".repeat(64), PROOF_SERVER))
        assertNotEquals(client, HmacPairingProofs.proof("K7QDM2PX9WTF", "m".repeat(64), "c".repeat(64), PROOF_CLIENT))
        assertNotEquals(client, HmacPairingProofs.proof("K7QDM2PX9WTF", "s".repeat(64), "m".repeat(64), PROOF_CLIENT))
    }

    @Test
    fun aSecretHasTwelveCharactersThatCannotBeConfused() {
        val random = SecureRandom()
        repeat(200) {
            val secret = newPairingSecret(random)
            assertEquals(12, secret.length)
            assertTrue(secret.all { it in "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" })
        }
    }
}
