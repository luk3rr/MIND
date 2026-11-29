/*
 * Filename: PairingWindow.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** How long a pairing secret lives (docs/sync-protocol.md, section 4). */
const val PAIRING_LIFETIME_MS = 120_000L

/** How many wrong secrets close the window. */
const val PAIRING_MAX_ATTEMPTS = 5

/**
 * The time during which this device accepts a new pairing: one secret, valid for a short while, for a few attempts,
 * and for one success. [newSecret] draws the secret (random bytes in base64url) and [nowMs] is the clock.
 */
class PairingWindow(
    private val nowMs: () -> Long,
    private val newSecret: () -> String,
    private val lifetimeMs: Long = PAIRING_LIFETIME_MS,
    private val maxAttempts: Int = PAIRING_MAX_ATTEMPTS,
) {
    private var secret: String? = null
    private var expiresAtMs = 0L
    private var attempts = 0

    /** Whether a secret can still be used. */
    val isOpen: Boolean get() = secret != null && nowMs() < expiresAtMs && attempts < maxAttempts

    /** Opens the window with a new secret (the one before it stops working) and returns it with its expiry. */
    fun open(): Pair<String, Long> {
        val fresh = newSecret()
        secret = fresh
        attempts = 0
        expiresAtMs = nowMs() + lifetimeMs
        return fresh to expiresAtMs
    }

    fun close() {
        secret = null
    }

    /** Whether [given] is the secret. A right one closes the window, a wrong one counts as an attempt. */
    fun accept(given: String): Boolean {
        val wanted = secret
        val right = isOpen && wanted != null && sameText(wanted, given)
        if (right) {
            close()
        } else if (isOpen) {
            attempts++
        }
        return right
    }

    /** Compares without stopping at the first difference, so the time does not tell how much matched. */
    private fun sameText(a: String, b: String): Boolean {
        var difference = a.length xor b.length
        for (i in 0 until minOf(a.length, b.length)) difference = difference or (a[i].code xor b[i].code)
        return difference == 0
    }
}
