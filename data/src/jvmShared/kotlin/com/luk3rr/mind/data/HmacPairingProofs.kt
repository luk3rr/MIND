/*
 * Filename: HmacPairingProofs.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.PairingProofs
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** The characters of a pairing secret: no `0`, `O`, `1` or `I`, so it can be read aloud and typed without doubt. */
private const val SECRET_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
private const val SECRET_LENGTH = 12

/** The proofs of the pairing secret: HMAC-SHA256 over the roles and the two fingerprints (docs/sync-protocol.md, 4). */
object HmacPairingProofs : PairingProofs {
    override fun proof(secret: String, serverFingerprint: String, clientFingerprint: String, role: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val message = "mind-pair-v1|$role|$serverFingerprint|$clientFingerprint"
        return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(message.toByteArray(Charsets.UTF_8)))
    }
}

/** A new pairing secret: 12 characters, 60 bits, from a secure random source. */
fun newPairingSecret(random: SecureRandom = SecureRandom()): String =
    String(CharArray(SECRET_LENGTH) { SECRET_ALPHABET[random.nextInt(SECRET_ALPHABET.length)] })
